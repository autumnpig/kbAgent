package com.kbagent.rag;

import org.springframework.stereotype.Component;
import java.util.*;

@Component
public class LexicalChunkReranker implements ChunkReranker {
    public List<RetrievedChunk> rerank(String query,List<RetrievedChunk> chunks){Set<String> terms=new HashSet<>(ChineseTerms.expand(query));return chunks.stream().map(c->{long overlap=SparseSearchService.tokens(c.content()).stream().filter(terms::contains).distinct().count();return new RetrievedChunk(c.chunkId(),c.documentId(),c.fileName(),c.pageNumber(),c.chunkIndex(),c.content(),Math.min(1.0,c.score()+overlap*.01));}).sorted(Comparator.comparingDouble(RetrievedChunk::score).reversed().thenComparing(RetrievedChunk::chunkId)).toList();}
}
