package com.kbagent.document;

import java.util.List;

public interface EmbeddingClient {

    List<float[]> embed(List<String> texts);
}
