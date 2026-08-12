package com.kbagent.knowledge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class KnowledgeBaseRepositoryIntegrationTest {

    @Autowired
    private KnowledgeBaseRepository repository;

    @Test
    void migrationCreatesKnowledgeBaseSchema() {
        String id = UUID.randomUUID().toString();
        repository.insert(id, "地灾规范", "迁移验收");

        assertThat(repository.findById(id)).get()
                .extracting(KnowledgeBaseRecord::name)
                .isEqualTo("地灾规范");
        assertThat(repository.countDocuments(id)).isZero();
        assertThat(repository.countSessions(id)).isZero();
    }
}
