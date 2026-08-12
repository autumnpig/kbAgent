package com.kbagent.rag;

public record RetrievalDiagnostics(
        String mode,
        int denseHits,
        int sparseHits,
        int fusedHits,
        int returnedHits,
        boolean denseDegraded,
        boolean sparseDegraded,
        boolean rerankDegraded,
        long durationMs,
        ChannelStatus denseStatus,
        ChannelStatus sparseStatus,
        ChannelStatus rerankStatus,
        FallbackMode fallbackMode,
        int rawDenseHits,
        int staleDenseDiscarded,
        int denseSearchRounds) {

    public enum ChannelStatus { SUCCESS, EMPTY, FAILED, TIMEOUT, DISABLED }
    public enum FallbackMode { NONE, DENSE_ONLY, SPARSE_ONLY, RRF_NO_RERANK, NO_RETRIEVAL }

    public static RetrievalDiagnostics uninitialized() {
        return new RetrievalDiagnostics("uninitialized", 0, 0, 0, 0, false, false, false, 0,
                ChannelStatus.DISABLED, ChannelStatus.DISABLED, ChannelStatus.DISABLED,
                FallbackMode.NONE, 0, 0, 0);
    }
}
