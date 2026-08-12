package com.kbagent.rag;

import java.util.List;

public interface ChunkReranker { List<RetrievedChunk> rerank(String query,List<RetrievedChunk> chunks); }
