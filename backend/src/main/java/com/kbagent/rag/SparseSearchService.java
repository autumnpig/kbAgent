package com.kbagent.rag;

import com.kbagent.document.MilvusSearchHit;
import com.kbagent.document.MilvusVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Milvus-native BM25 sparse channel over lexicalized Chinese and identifier terms. */
@Service
public class SparseSearchService {
    private final MilvusVectorStore vectors;private final RagRepository repository;private final int candidates;
    private final Set<String> backfilled=ConcurrentHashMap.newKeySet();
    public SparseSearchService(MilvusVectorStore vectors,RagRepository repository,@Value("${kbagent.rag.sparse-candidates:15}")int candidates){this.vectors=vectors;this.repository=repository;this.candidates=candidates;}
    public List<RetrievedChunk> search(String kb,String query){String expanded=String.join(" ",ChineseTerms.expand(query));if(expanded.isBlank())return List.of();if(!backfilled.contains(kb)){vectors.upsertSparse(kb,repository.findCurrentChunks(kb));backfilled.add(kb);}List<MilvusSearchHit> hits=vectors.searchSparse(kb,expanded,candidates);return repository.resolveSearchHits(kb,hits.stream().map(h->new VectorSearchHit(h.chunkId(),h.score())).toList(),candidates);}
    static List<String> tokens(String text){String lexical=MilvusVectorStore.lexicalize(text);return lexical.isBlank()?List.of():List.of(lexical.split(" "));}
}
