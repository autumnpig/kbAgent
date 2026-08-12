package com.kbagent.rag;

import com.kbagent.document.DocumentChunk;
import com.kbagent.document.DocumentRecord;
import com.kbagent.document.DocumentRepository;
import com.kbagent.document.DocumentStatus;
import com.kbagent.knowledge.KnowledgeBaseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RagRepositoryIntegrationTest {

    @Autowired RagRepository repository;
    @Autowired KnowledgeBaseRepository knowledgeBases;
    @Autowired DocumentRepository documents;

    @Test
    void authoritativeQueryKeepsOnlyCurrentCompletedChunksFromRequestedKnowledgeBase() {
        String kb = createKnowledgeBase("目标");
        String otherKb = createKnowledgeBase("其他");
        DocumentRecord current = createDocument(kb, DocumentStatus.COMPLETED, 2, "current.pdf");
        DocumentRecord processing = createDocument(kb, DocumentStatus.PROCESSING, 1, "processing.pdf");
        DocumentRecord other = createDocument(otherKb, DocumentStatus.COMPLETED, 1, "other.pdf");
        DocumentChunk currentChunk = chunk(current, 2, "当前正文");
        DocumentChunk staleChunk = chunk(current, 1, "旧正文");
        DocumentChunk processingChunk = chunk(processing, 1, "处理中正文");
        DocumentChunk otherChunk = chunk(other, 1, "其他库正文");
        documents.replaceChunks(current.id(), 2, List.of(currentChunk));
        documents.replaceChunks(current.id(), 1, List.of(staleChunk));
        documents.replaceChunks(processing.id(), 1, List.of(processingChunk));
        documents.replaceChunks(other.id(), 1, List.of(otherChunk));

        List<RetrievedChunk> result = repository.resolveSearchHits(kb, List.of(
                new VectorSearchHit(staleChunk.id(), 0.99),
                new VectorSearchHit(processingChunk.id(), 0.98),
                new VectorSearchHit(otherChunk.id(), 0.97),
                new VectorSearchHit(currentChunk.id(), 0.80)
        ), 5);

        assertThat(result).extracting(RetrievedChunk::chunkId).containsExactly(currentChunk.id());
    }

    @Test
    void citationRemainsAsSnapshotAfterDocumentIsDeleted() {
        String kb = createKnowledgeBase("引用");
        repository.insertSession("session-1", kb, "会话");
        repository.insertMessage("user-1", "session-1", ChatRole.USER, "问题", null, null,
                MessageStatus.COMPLETED, false, null);
        repository.insertMessage("assistant-1", "session-1", ChatRole.ASSISTANT, "", null, "user-1",
                MessageStatus.PENDING, false, null);
        Citation citation = new Citation("DOCUMENT", UUID.randomUUID().toString(), "已删除.pdf", 4,
                UUID.randomUUID().toString(), 2, "当时的原文", 0.88);
        repository.completeAssistant("assistant-1", "回答", false, "model", List.of(citation));

        ChatMessage loaded = repository.findMessage("assistant-1").orElseThrow();

        assertThat(loaded.citations()).containsExactly(citation);
    }

    @Test
    void terminalTransitionsUseCompareAndSetAndPersistMetrics() {
        String kb = createKnowledgeBase("流式");
        repository.insertSession("stream-session", kb, "新会话");
        repository.insertMessage("stream-user", "stream-session", ChatRole.USER, "问题", "request", null,
                MessageStatus.COMPLETED, false, null);
        repository.insertMessage("stream-assistant", "stream-session", ChatRole.ASSISTANT, "", null, "stream-user",
                MessageStatus.PENDING, false, null);

        assertThat(repository.completeAssistantCas("stream-assistant", "回答", false, "model", List.of(),
                new ChatUsage(10, 5, 2), 123, 45L)).isOne();
        assertThat(repository.cancelAssistant("stream-assistant", "partial", 200)).isZero();
        assertThat(repository.failAssistantCas("stream-assistant", "失败", "model", 200)).isZero();
        assertThat(repository.findMessage("stream-assistant").orElseThrow().status()).isEqualTo(MessageStatus.COMPLETED);
        assertThat(repository.findMetrics("stream-assistant")).isEqualTo(new StreamMetrics(10, 5, 15, 123, 45L, 2));
    }

    @Test
    void streamingStagesAndCancellationPreservePartialContent() {
        String kb = createKnowledgeBase("取消");
        repository.insertSession("cancel-session", kb, "新会话");
        repository.insertMessage("cancel-user", "cancel-session", ChatRole.USER, "问题", "cancel-request", null,
                MessageStatus.COMPLETED, false, null);
        repository.insertMessage("cancel-assistant", "cancel-session", ChatRole.ASSISTANT, "", null, "cancel-user",
                MessageStatus.PENDING, false, null);

        assertThat(repository.transitionAssistant("cancel-assistant", MessageStatus.PENDING,
                MessageStatus.RETRIEVING)).isOne();
        assertThat(repository.transitionAssistant("cancel-assistant", MessageStatus.RETRIEVING,
                MessageStatus.GENERATING)).isOne();
        assertThat(repository.cancelAssistant("cancel-assistant", "已生成前缀", 50)).isOne();

        ChatMessage cancelled = repository.findMessage("cancel-assistant").orElseThrow();
        assertThat(cancelled.status()).isEqualTo(MessageStatus.CANCELLED);
        assertThat(cancelled.content()).isEqualTo("已生成前缀");
    }

    @Test
    void neighborExpansionUsesOnlyCurrentCompletedVersion() {
        String kb=createKnowledgeBase("邻块");DocumentRecord document=createDocument(kb,DocumentStatus.COMPLETED,2,"neighbors.pdf");
        DocumentRecord processing=createDocument(kb,DocumentStatus.PROCESSING,1,"processing-neighbors.pdf");
        DocumentRecord other=createDocument(createKnowledgeBase("其他邻块"),DocumentStatus.COMPLETED,1,"other-neighbors.pdf");
        DocumentChunk zero=new DocumentChunk(UUID.randomUUID().toString(),document.id(),2,0,1,"前文",2);
        DocumentChunk one=new DocumentChunk(UUID.randomUUID().toString(),document.id(),2,1,1,"命中",2);
        DocumentChunk two=new DocumentChunk(UUID.randomUUID().toString(),document.id(),2,2,2,"后文",2);
        DocumentChunk stale=new DocumentChunk(UUID.randomUUID().toString(),document.id(),1,1,1,"旧版本命中",2);
        DocumentChunk pending=new DocumentChunk(UUID.randomUUID().toString(),processing.id(),1,1,1,"处理中",2);
        DocumentChunk otherChunk=new DocumentChunk(UUID.randomUUID().toString(),other.id(),1,1,1,"其他库",2);
        documents.replaceChunks(document.id(),2,List.of(zero,one,two));
        documents.replaceChunks(document.id(),1,List.of(stale));documents.replaceChunks(processing.id(),1,List.of(pending));documents.replaceChunks(other.id(),1,List.of(otherChunk));
        List<RetrievedChunk> neighbors=repository.findNeighbors(kb,List.of(new RetrievedChunk(one.id(),document.id(),document.fileName(),1,1,"命中",1)),1);
        assertThat(neighbors).extracting(RetrievedChunk::chunkIndex).containsExactly(0,1,2);
        assertThat(neighbors).extracting(RetrievedChunk::content).doesNotContain("旧版本命中","处理中","其他库");
    }

    private String createKnowledgeBase(String prefix) {
        String id = UUID.randomUUID().toString();
        knowledgeBases.insert(id, prefix + id, null);
        return id;
    }

    private DocumentRecord createDocument(String kb, DocumentStatus status, int version, String file) {
        String id = UUID.randomUUID().toString();
        DocumentRecord record = new DocumentRecord(id, kb, file, "application/pdf", 1, "objects/" + id,
                status, version, 100, 1, null, Instant.now(), Instant.now());
        documents.insert(record);
        return record;
    }

    private DocumentChunk chunk(DocumentRecord document, int version, String content) {
        return new DocumentChunk(UUID.randomUUID().toString(), document.id(), version, 0, 1, content, 4);
    }
}
