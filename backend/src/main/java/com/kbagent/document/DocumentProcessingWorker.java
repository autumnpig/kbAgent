package com.kbagent.document;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

@Component
@ConditionalOnProperty(name = "kbagent.document.jobs-enabled", havingValue = "true", matchIfMissing = true)
public class DocumentProcessingWorker {

    private static final Logger log = LoggerFactory.getLogger(DocumentProcessingWorker.class);

    private final DocumentRepository repository;
    private final DocumentStorage storage;
    private final DocumentParser parser;
    private final TokenChunker chunker;
    private final EmbeddingClient embeddingClient;
    private final MilvusVectorStore vectorStore;
    private final DocumentProgressStore progressStore;
    private final TransactionTemplate transactionTemplate;

    public DocumentProcessingWorker(
            DocumentRepository repository,
            DocumentStorage storage,
            DocumentParser parser,
            TokenChunker chunker,
            EmbeddingClient embeddingClient,
            MilvusVectorStore vectorStore,
            DocumentProgressStore progressStore,
            TransactionTemplate transactionTemplate
    ) {
        this.repository = repository;
        this.storage = storage;
        this.parser = parser;
        this.chunker = chunker;
        this.embeddingClient = embeddingClient;
        this.vectorStore = vectorStore;
        this.progressStore = progressStore;
        this.transactionTemplate = transactionTemplate;
    }

    @RabbitListener(queues = DocumentMessagingConfiguration.QUEUE)
    public void process(DocumentProcessMessage message) {
        if (repository.claimProcessing(message.documentId(), message.processingVersion()) != 1) {
            log.info("Ignoring duplicate or stale document message: {} v{}", message.documentId(), message.processingVersion());
            return;
        }
        progress(message, 10);
        Path temporaryFile = null;
        try {
            DocumentRecord document = repository.findById(message.documentId())
                    .orElseThrow(() -> new IllegalStateException("Document no longer exists"));
            temporaryFile = Files.createTempFile("kbagent-document-", ".bin");
            try (InputStream inputStream = storage.download(document.objectKey())) {
                Files.copy(inputStream, temporaryFile, StandardCopyOption.REPLACE_EXISTING);
            }
            progress(message, 30);
            ParsedDocument parsed = parser.parse(temporaryFile, document.fileName());
            List<DocumentChunk> chunks = chunker.chunk(document.id(), message.processingVersion(), parsed);
            progress(message, 55);
            List<float[]> vectors = embeddingClient.embed(chunks.stream().map(DocumentChunk::content).toList());
            progress(message, 75);
            vectorStore.replaceDocument(document, chunks, vectors);
            progress(message, 90);
            transactionTemplate.executeWithoutResult(status -> {
                repository.replaceChunks(document.id(), message.processingVersion(), chunks);
                repository.markCompleted(document.id(), message.processingVersion(), chunks.size());
            });
            progressStore.save(document.id(), DocumentStatus.COMPLETED, 100, null);
        } catch (Exception exception) {
            String error = rootMessage(exception);
            repository.markFailed(message.documentId(), message.processingVersion(), error);
            progressStore.save(message.documentId(), DocumentStatus.FAILED, 0, error);
            log.error("Document processing failed for {} v{}", message.documentId(), message.processingVersion(), exception);
        } finally {
            if (temporaryFile != null) {
                try {
                    Files.deleteIfExists(temporaryFile);
                } catch (Exception exception) {
                    log.warn("Unable to remove temporary document {}", temporaryFile, exception);
                }
            }
        }
    }

    private void progress(DocumentProcessMessage message, int progress) {
        repository.updateProgress(message.documentId(), message.processingVersion(), progress);
        progressStore.save(message.documentId(), DocumentStatus.PROCESSING, progress, null);
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
