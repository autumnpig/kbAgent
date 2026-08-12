package com.kbagent.document;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DocumentProcessingWorkerTest {

    @Test
    void ignoresDuplicateOrStaleMessage() {
        DocumentRepository repository = mock(DocumentRepository.class);
        DocumentStorage storage = mock(DocumentStorage.class);
        DocumentParser parser = mock(DocumentParser.class);
        TokenChunker chunker = mock(TokenChunker.class);
        EmbeddingClient embeddingClient = mock(EmbeddingClient.class);
        MilvusVectorStore vectorStore = mock(MilvusVectorStore.class);
        DocumentProgressStore progressStore = mock(DocumentProgressStore.class);
        TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
        when(repository.claimProcessing("document-1", 2)).thenReturn(0);

        DocumentProcessingWorker worker = new DocumentProcessingWorker(
                repository,
                storage,
                parser,
                chunker,
                embeddingClient,
                vectorStore,
                progressStore,
                transactionTemplate
        );

        worker.process(new DocumentProcessMessage("document-1", 2));

        verifyNoInteractions(storage, parser, chunker, embeddingClient, vectorStore, progressStore, transactionTemplate);
    }

    @Test
    void ignoresDuplicateMessageAfterAProcessingFailure() {
        DocumentRepository repository = mock(DocumentRepository.class);
        DocumentStorage storage = mock(DocumentStorage.class);
        DocumentParser parser = mock(DocumentParser.class);
        TokenChunker chunker = mock(TokenChunker.class);
        EmbeddingClient embeddingClient = mock(EmbeddingClient.class);
        MilvusVectorStore vectorStore = mock(MilvusVectorStore.class);
        DocumentProgressStore progressStore = mock(DocumentProgressStore.class);
        TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
        when(repository.claimProcessing("failed-document", 1)).thenReturn(0);

        DocumentProcessingWorker worker = new DocumentProcessingWorker(
                repository,
                storage,
                parser,
                chunker,
                embeddingClient,
                vectorStore,
                progressStore,
                transactionTemplate
        );

        worker.process(new DocumentProcessMessage("failed-document", 1));

        verifyNoInteractions(storage, parser, chunker, embeddingClient, vectorStore, progressStore, transactionTemplate);
    }
}
