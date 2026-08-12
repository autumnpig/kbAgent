package com.kbagent.rag;

import com.kbagent.document.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SparseSearchServiceTest {
    @Test void expandsChineseSynonymsBackfillsOnceAndResolvesMilvusBm25Hits(){MilvusVectorStore vectors=mock(MilvusVectorStore.class);RagRepository repo=mock(RagRepository.class);RetrievedChunk chunk=new RetrievedChunk("a","d","a",1,0,"危岩落石，应立即撤离",2.1);when(repo.findCurrentChunks("kb")).thenReturn(List.of(chunk));when(vectors.searchSparse(eq("kb"),contains("危 岩"),eq(10))).thenReturn(List.of(new MilvusSearchHit("a",2.1)));when(repo.resolveSearchHits(eq("kb"),anyList(),eq(10))).thenReturn(List.of(chunk));var service=new SparseSearchService(vectors,repo,10);assertThat(service.search("kb","崩塌后如何疏散")).containsExactly(chunk);assertThat(service.search("kb","崩塌后如何疏散")).containsExactly(chunk);verify(vectors,times(1)).upsertSparse("kb",List.of(chunk));}
    @Test void lexicalizerPreservesIdentifiersAndSegmentsChinese(){assertThat(MilvusVectorStore.lexicalize("编号 QLG-20260812-003，危岩")).isEqualTo("编 号 qlg-20260812-003 危 岩");}
}
