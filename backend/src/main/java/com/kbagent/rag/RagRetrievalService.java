package com.kbagent.rag;

import com.kbagent.document.*;
import jakarta.annotation.PreDestroy;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static com.kbagent.rag.RetrievalDiagnostics.ChannelStatus;
import static com.kbagent.rag.RetrievalDiagnostics.FallbackMode;

@Service
public class RagRetrievalService {
    private static final Logger log=LoggerFactory.getLogger(RagRetrievalService.class);
    private final EmbeddingClient embedding;private final MilvusVectorStore vectors;private final RagRepository repository;private final SparseSearchService sparse;private final ChunkReranker reranker;
    private final int topK,denseCandidates,denseMaxCandidates,rrfK,neighborWindow,tokenBudget;private final boolean denseOnly,rerankEnabled;private final Duration rerankTimeout,channelTimeout;
    private final ExecutorService executor=Executors.newVirtualThreadPerTaskExecutor();
    private final ThreadLocal<RetrievalDiagnostics> diagnostics=ThreadLocal.withInitial(RetrievalDiagnostics::uninitialized);
    public RagRetrievalService(EmbeddingClient embedding,MilvusVectorStore vectors,RagRepository repository,SparseSearchService sparse,ChunkReranker reranker,
            @Value("${kbagent.rag.top-k:5}")int topK,@Value("${kbagent.rag.dense-candidates:15}")int denseCandidates,
            @Value("${kbagent.rag.dense-max-candidates:240}")int denseMaxCandidates,@Value("${kbagent.rag.rrf-k:60}")int rrfK,
            @Value("${kbagent.rag.neighbor-window:1}")int neighborWindow,@Value("${kbagent.rag.retrieval-token-budget:4000}")int tokenBudget,
            @Value("${kbagent.rag.retrieval-mode:hybrid}")String mode,@Value("${kbagent.rag.rerank-enabled:true}")boolean rerankEnabled,
            @Value("${kbagent.rag.rerank-timeout:500ms}")Duration rerankTimeout,
            @Value("${kbagent.rag.channel-timeout:5s}")Duration channelTimeout){this.embedding=embedding;this.vectors=vectors;this.repository=repository;this.sparse=sparse;this.reranker=reranker;this.topK=topK;this.denseCandidates=denseCandidates;this.denseMaxCandidates=Math.max(denseCandidates,denseMaxCandidates);this.rrfK=rrfK;this.neighborWindow=neighborWindow;this.tokenBudget=tokenBudget;this.denseOnly="dense-only".equalsIgnoreCase(mode);this.rerankEnabled=rerankEnabled;this.rerankTimeout=rerankTimeout;this.channelTimeout=channelTimeout;}

    @PreDestroy void closeExecutor(){executor.shutdownNow();}

    public List<RetrievedChunk> retrieve(String kb,String question){
        long start=System.nanoTime(),deadline=start+channelTimeout.toNanos();
        Future<DenseResult> denseFuture=executor.submit(()->dense(kb,question));
        Future<List<RetrievedChunk>> sparseFuture=denseOnly?null:executor.submit(()->sparse.search(kb,question));
        Attempt<DenseResult> denseAttempt=await(denseFuture,deadline,"Dense",DenseResult.empty());
        Attempt<List<RetrievedChunk>> sparseAttempt=denseOnly?Attempt.disabled(List.of()):await(sparseFuture,deadline,"Sparse",List.of());
        List<RetrievedChunk> dense=denseAttempt.value().chunks(),lexical=sparseAttempt.value();
        if(!denseAttempt.usable()&&!sparseAttempt.usable()){
            diagnostics.set(diag(start,denseAttempt,sparseAttempt,ChannelStatus.DISABLED,FallbackMode.NO_RETRIEVAL,denseAttempt.value(),0,0));
            throw new IllegalStateException("所有检索通道均不可用");
        }
        List<RetrievedChunk> fused=denseOnly?dense:rrf(dense,lexical);ChannelStatus rerankStatus=rerankEnabled?ChannelStatus.EMPTY:ChannelStatus.DISABLED;
        if(rerankEnabled&&!fused.isEmpty()){
            List<RetrievedChunk> rerankInput=fused;
            Attempt<List<RetrievedChunk>> reranked=await(executor.submit(()->reranker.rerank(question,rerankInput)),System.nanoTime()+rerankTimeout.toNanos(),"Rerank",List.of());
            rerankStatus=reranked.status();if(reranked.usable())fused=reranked.value();
        }
        List<RetrievedChunk> seeds=fused.stream().limit(topK).toList();List<RetrievedChunk> expanded=new ArrayList<>(seeds);try{expanded.addAll(scoreNeighbors(repository.findNeighbors(kb,seeds,neighborWindow),seeds));}catch(RuntimeException e){log.warn("Neighbor expansion degraded",e);}
        List<RetrievedChunk> result=budget(dedupe(expanded),tokenBudget,topK+topK*neighborWindow*2);
        FallbackMode fallback=fallback(denseAttempt.status(),sparseAttempt.status(),rerankStatus);
        diagnostics.set(diag(start,denseAttempt,sparseAttempt,rerankStatus,fallback,denseAttempt.value(),fused.size(),result.size()));return result;
    }
    public RetrievalDiagnostics diagnostics(){return diagnostics.get();}

    private DenseResult dense(String kb,String question){
        List<float[]> embedded=embedding.embed(List.of(question));if(embedded.size()!=1)throw new IllegalStateException("查询向量数量错误");
        int limit=Math.min(denseMaxCandidates,Math.max(denseCandidates,topK*6)),raw=0,rounds=0;List<RetrievedChunk> valid=List.of();
        while(true){rounds++;List<MilvusSearchHit> hits=vectors.search(kb,embedded.getFirst(),limit);raw=Math.max(raw,hits.size());valid=repository.resolveSearchHits(kb,hits.stream().map(h->new VectorSearchHit(h.chunkId(),h.score())).toList(),denseCandidates);if(valid.size()>=topK||limit>=denseMaxCandidates||hits.size()<limit)break;limit=Math.min(denseMaxCandidates,limit*2);}
        return new DenseResult(valid,raw,Math.max(0,raw-valid.size()),rounds);
    }
    private <T> Attempt<T> await(Future<T> future,long deadline,String channel,T emptyValue){try{long remaining=deadline-System.nanoTime();if(remaining<=0)throw new TimeoutException();T value=future.get(remaining,TimeUnit.NANOSECONDS);boolean empty=value instanceof Collection<?> c&&c.isEmpty()||value instanceof DenseResult d&&d.chunks().isEmpty();return new Attempt<>(value,empty?ChannelStatus.EMPTY:ChannelStatus.SUCCESS);}catch(TimeoutException e){future.cancel(true);log.warn("{} retrieval timed out",channel);return Attempt.failed(emptyValue,ChannelStatus.TIMEOUT);}catch(Exception e){future.cancel(true);log.warn("{} retrieval degraded",channel,e);return Attempt.failed(emptyValue,ChannelStatus.FAILED);}}
    private RetrievalDiagnostics diag(long start,Attempt<DenseResult>d,Attempt<List<RetrievedChunk>>s,ChannelStatus rerank,FallbackMode fallback,DenseResult dense,int fused,int returned){return new RetrievalDiagnostics(denseOnly?"dense-only":"hybrid-milvus-bm25",dense.chunks().size(),s.value().size(),fused,returned,!d.usable(),!s.usable()&&s.status()!=ChannelStatus.DISABLED,rerank==ChannelStatus.FAILED||rerank==ChannelStatus.TIMEOUT,(System.nanoTime()-start)/1_000_000,d.status(),s.status(),rerank,fallback,dense.rawHits(),dense.staleDiscarded(),dense.rounds());}
    private FallbackMode fallback(ChannelStatus d,ChannelStatus s,ChannelStatus r){if(denseOnly)return FallbackMode.NONE;if(!usable(d)&&usable(s))return FallbackMode.SPARSE_ONLY;if(usable(d)&&!usable(s))return FallbackMode.DENSE_ONLY;if(r==ChannelStatus.FAILED||r==ChannelStatus.TIMEOUT)return FallbackMode.RRF_NO_RERANK;return FallbackMode.NONE;}
    private static boolean usable(ChannelStatus s){return s==ChannelStatus.SUCCESS||s==ChannelStatus.EMPTY;}
    private List<RetrievedChunk> rrf(List<RetrievedChunk>a,List<RetrievedChunk>b){Map<String,Double> scores=new HashMap<>();Map<String,RetrievedChunk> chunks=new LinkedHashMap<>();rank(a,scores,chunks);rank(b,scores,chunks);double max=scores.values().stream().mapToDouble(Double::doubleValue).max().orElse(1);return chunks.values().stream().map(c->new RetrievedChunk(c.chunkId(),c.documentId(),c.fileName(),c.pageNumber(),c.chunkIndex(),c.content(),scores.get(c.chunkId())/max)).sorted(Comparator.comparingDouble(RetrievedChunk::score).reversed().thenComparing(RetrievedChunk::chunkId)).toList();}
    private void rank(List<RetrievedChunk> list,Map<String,Double> scores,Map<String,RetrievedChunk> chunks){for(int i=0;i<list.size();i++){RetrievedChunk c=list.get(i);chunks.putIfAbsent(c.chunkId(),c);scores.merge(c.chunkId(),1.0/(rrfK+i+1),Double::sum);}}
    private List<RetrievedChunk> dedupe(List<RetrievedChunk> chunks){LinkedHashMap<String,RetrievedChunk> unique=new LinkedHashMap<>();chunks.forEach(c->unique.putIfAbsent(c.chunkId(),c));return List.copyOf(unique.values());}
    private List<RetrievedChunk> scoreNeighbors(List<RetrievedChunk> neighbors,List<RetrievedChunk> seeds){return neighbors.stream().map(n->{double parent=seeds.stream().filter(s->s.documentId().equals(n.documentId())).min(Comparator.comparingInt(s->Math.abs(s.chunkIndex()-n.chunkIndex()))).map(RetrievedChunk::score).orElse(0.0);return new RetrievedChunk(n.chunkId(),n.documentId(),n.fileName(),n.pageNumber(),n.chunkIndex(),n.content(),parent*.95);}).toList();}
    static List<RetrievedChunk> budget(List<RetrievedChunk> chunks,int budget,int limit){List<RetrievedChunk> out=new ArrayList<>();int used=0;for(RetrievedChunk c:chunks){int tokens=Math.max(1,(c.content().codePointCount(0,c.content().length())+2)/3);if(used+tokens>budget)continue;out.add(c);used+=tokens;if(out.size()>=limit)break;}return out;}
    private record DenseResult(List<RetrievedChunk> chunks,int rawHits,int staleDiscarded,int rounds){static DenseResult empty(){return new DenseResult(List.of(),0,0,0);}}
    private record Attempt<T>(T value,ChannelStatus status){boolean usable(){return RagRetrievalService.usable(status);}static <T>Attempt<T> failed(T value,ChannelStatus status){return new Attempt<>(value,status);}static <T>Attempt<T> disabled(T value){return new Attempt<>(value,ChannelStatus.DISABLED);}}
}
