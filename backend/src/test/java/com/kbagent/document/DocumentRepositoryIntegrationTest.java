package com.kbagent.document;

import com.kbagent.knowledge.KnowledgeBaseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DocumentRepositoryIntegrationTest {

    @Autowired
    private DocumentRepository repository;

    @Autowired
    private KnowledgeBaseRepository knowledgeBaseRepository;

    @Test
    void aFailedVersionCannotBeClaimedAgainByDuplicateDelivery() {
        DocumentRecord document = insertDocument(DocumentStatus.FAILED);

        assertThat(repository.claimProcessing(document.id(), 1)).isZero();
        assertThat(repository.findById(document.id())).get()
                .extracting(DocumentRecord::status)
                .isEqualTo(DocumentStatus.FAILED);
    }

    @Test
    void processingDocumentCannotTransitionToDeleting() {
        DocumentRecord document = insertDocument(DocumentStatus.PROCESSING);

        assertThat(repository.markDeleting(document.id())).isZero();
        assertThat(repository.findById(document.id())).get()
                .extracting(DocumentRecord::status)
                .isEqualTo(DocumentStatus.PROCESSING);
    }

    private DocumentRecord insertDocument(DocumentStatus status) {
        String knowledgeBaseId = UUID.randomUUID().toString();
        knowledgeBaseRepository.insert(knowledgeBaseId, "测试知识库-" + knowledgeBaseId, null);
        String documentId = UUID.randomUUID().toString();
        DocumentRecord document = new DocumentRecord(
                documentId,
                knowledgeBaseId,
                "测试.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                10,
                "knowledge-base/" + knowledgeBaseId + "/" + documentId + "/测试.docx",
                status,
                1,
                status == DocumentStatus.PROCESSING ? 10 : 0,
                0,
                status == DocumentStatus.FAILED ? "expected failure" : null,
                Instant.now(),
                Instant.now()
        );
        repository.insert(document);
        return document;
    }
}
