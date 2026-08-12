package com.kbagent.document;

import com.kbagent.common.error.BusinessException;
import com.kbagent.knowledge.KnowledgeBaseService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class DocumentService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "docx");

    private final DocumentRepository repository;
    private final KnowledgeBaseService knowledgeBaseService;
    private final DocumentStorage storage;
    private final MilvusVectorStore vectorStore;
    private final DocumentProgressStore progressStore;
    private final TransactionTemplate transactionTemplate;
    private final long maxFileBytes;

    public DocumentService(
            DocumentRepository repository,
            KnowledgeBaseService knowledgeBaseService,
            DocumentStorage storage,
            MilvusVectorStore vectorStore,
            DocumentProgressStore progressStore,
            TransactionTemplate transactionTemplate,
            @Value("${kbagent.document.max-file-bytes}") long maxFileBytes
    ) {
        this.repository = repository;
        this.knowledgeBaseService = knowledgeBaseService;
        this.storage = storage;
        this.vectorStore = vectorStore;
        this.progressStore = progressStore;
        this.transactionTemplate = transactionTemplate;
        this.maxFileBytes = maxFileBytes;
    }

    public DocumentRecord upload(String knowledgeBaseId, MultipartFile file) {
        knowledgeBaseService.get(knowledgeBaseId);
        ValidatedFile validated = validate(file);
        String documentId = UUID.randomUUID().toString();
        String objectKey = "knowledge-base/%s/%s/%s".formatted(
                knowledgeBaseId,
                documentId,
                validated.fileName()
        );
        try {
            storage.upload(objectKey, file.getInputStream(), validated.size(), validated.contentType());
        } catch (IOException exception) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, 40012, "无法读取上传文件");
        }

        Instant now = Instant.now();
        DocumentRecord document = new DocumentRecord(
                documentId,
                knowledgeBaseId,
                validated.fileName(),
                validated.contentType(),
                validated.size(),
                objectKey,
                DocumentStatus.PENDING,
                1,
                0,
                0,
                null,
                now,
                now
        );
        try {
            transactionTemplate.executeWithoutResult(status -> {
                repository.insert(document);
                repository.insertJob(documentId, 1);
            });
        } catch (RuntimeException exception) {
            try {
                storage.delete(objectKey);
            } catch (RuntimeException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw exception;
        }
        progressStore.save(documentId, DocumentStatus.PENDING, 0, null);
        return get(documentId);
    }

    public List<DocumentRecord> list(String knowledgeBaseId) {
        knowledgeBaseService.get(knowledgeBaseId);
        return repository.findByKnowledgeBase(knowledgeBaseId);
    }

    public DocumentRecord get(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, 40402, "文档不存在"));
    }

    public DocumentRecord retry(String id) {
        DocumentRecord current = get(id);
        if (current.status() != DocumentStatus.FAILED) {
            throw new BusinessException(HttpStatus.CONFLICT, 40903, "只有处理失败的文档可以重试");
        }
        int nextVersion = current.processingVersion() + 1;
        transactionTemplate.executeWithoutResult(status -> {
            if (repository.prepareRetry(id, current.processingVersion()) != 1) {
                throw new BusinessException(HttpStatus.CONFLICT, 40904, "文档状态已变化，请刷新后重试");
            }
            repository.insertJob(id, nextVersion);
        });
        progressStore.save(id, DocumentStatus.PENDING, 0, null);
        return get(id);
    }

    public void delete(String id) {
        DocumentRecord document = get(id);
        if (repository.markDeleting(id) != 1) {
            throw new BusinessException(HttpStatus.CONFLICT, 40905, "文档正在处理中，请等待处理结束后删除");
        }
        progressStore.save(id, DocumentStatus.DELETING, document.progress(), null);
        try {
            vectorStore.deleteByDocument(id);
            storage.delete(document.objectKey());
            transactionTemplate.executeWithoutResult(status -> repository.delete(id));
            progressStore.delete(id);
        } catch (RuntimeException exception) {
            repository.markDeleteFailed(id, rootMessage(exception));
            progressStore.save(id, DocumentStatus.DELETE_FAILED, document.progress(), rootMessage(exception));
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, 50301, "文档清理失败，可再次执行删除");
        }
    }

    public List<DocumentChunk> chunks(String documentId) {
        get(documentId);
        return repository.findChunks(documentId);
    }

    private ValidatedFile validate(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, 40010, "请选择非空 PDF 或 DOCX 文件");
        }
        if (file.getSize() > maxFileBytes) {
            throw new BusinessException(HttpStatus.PAYLOAD_TOO_LARGE, 41301, "文件超过允许的大小");
        }
        String fileName = sanitizeFileName(file.getOriginalFilename());
        int dot = fileName.lastIndexOf('.');
        String extension = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, 41501, "仅支持 PDF 和 DOCX 文件");
        }
        String contentType = file.getContentType();
        if (contentType == null || contentType.isBlank() || "application/octet-stream".equals(contentType)) {
            contentType = extension.equals("pdf")
                    ? "application/pdf"
                    : "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }
        return new ValidatedFile(fileName, contentType, file.getSize());
    }

    private String sanitizeFileName(String originalName) {
        String value = originalName == null ? "" : originalName.replace('\\', '/');
        int slash = value.lastIndexOf('/');
        value = slash >= 0 ? value.substring(slash + 1) : value;
        value = value.replaceAll("[\\p{Cntrl}]", "").trim();
        if (value.isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, 40011, "文件名不能为空");
        }
        if (value.length() > 255) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, 40013, "文件名不能超过 255 个字符");
        }
        return value;
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    private record ValidatedFile(String fileName, String contentType, long size) {
    }
}
