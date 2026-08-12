package com.kbagent.document;

import com.kbagent.common.error.BusinessException;
import com.kbagent.knowledge.KnowledgeBaseService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class DocumentServiceTest {

    @Test
    void rejectsFileLargerThanConfiguredLimitBeforeStorage() {
        DocumentRepository repository = mock(DocumentRepository.class);
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        DocumentStorage storage = mock(DocumentStorage.class);
        DocumentService service = new DocumentService(
                repository,
                knowledgeBaseService,
                storage,
                mock(MilvusVectorStore.class),
                mock(DocumentProgressStore.class),
                mock(TransactionTemplate.class),
                4
        );
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "灾害调查.pdf",
                "application/pdf",
                new byte[]{1, 2, 3, 4, 5}
        );

        assertThatThrownBy(() -> service.upload("knowledge-base-1", file))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.status()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
                    assertThat(exception.code()).isEqualTo(41301);
                });
        verifyNoInteractions(storage, repository);
    }
}
