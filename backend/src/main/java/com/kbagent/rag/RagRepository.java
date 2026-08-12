package com.kbagent.rag;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class RagRepository {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    public RagRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.namedJdbc = new NamedParameterJdbcTemplate(jdbc);
    }

    public void insertSession(String id, String knowledgeBaseId, String title) {
        jdbc.update("INSERT INTO chat_session (id, knowledge_base_id, title) VALUES (?, ?, ?)",
                id, knowledgeBaseId, title);
    }

    public Optional<ChatSession> findSession(String id) {
        return jdbc.query("""
                        SELECT id, knowledge_base_id, title, created_at, updated_at
                        FROM chat_session WHERE id = ?
                        """, this::mapSession, id)
                .stream().findFirst();
    }

    public List<ChatSession> findSessions(String knowledgeBaseId) {
        return jdbc.query("""
                        SELECT id, knowledge_base_id, title, created_at, updated_at
                        FROM chat_session WHERE knowledge_base_id = ? ORDER BY updated_at DESC, id
                        """, this::mapSession, knowledgeBaseId);
    }

    public void insertMessage(
            String id, String sessionId, ChatRole role, String content, String clientRequestId,
            String replyToMessageId, MessageStatus status, boolean refused, String model
    ) {
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO chat_message (
                        id, session_id, role, content, client_request_id, reply_to_message_id,
                        status, refused, model
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """);
            statement.setString(1, id);
            statement.setString(2, sessionId);
            statement.setString(3, role.name());
            statement.setString(4, content);
            if (clientRequestId == null) statement.setNull(5, Types.VARCHAR); else statement.setString(5, clientRequestId);
            if (replyToMessageId == null) statement.setNull(6, Types.CHAR); else statement.setString(6, replyToMessageId);
            statement.setString(7, status.name());
            statement.setBoolean(8, refused);
            if (model == null) statement.setNull(9, Types.VARCHAR); else statement.setString(9, model);
            return statement;
        });
    }

    public void completeAssistant(String id, String content, boolean refused, String model, List<Citation> citations) {
        jdbc.update("""
                UPDATE chat_message SET content = ?, status = 'COMPLETED', refused = ?, model = ? WHERE id = ?
                """, content, refused, model, id);
        for (int index = 0; index < citations.size(); index++) {
            Citation citation = citations.get(index);
            int ordinal = index;
            jdbc.update(connection -> {
                var statement = connection.prepareStatement("""
                        INSERT INTO chat_citation (
                            id, message_id, ordinal_no, source_type, document_id, file_name,
                            page_number, chunk_id, chunk_index, content_snapshot, relevance_score
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """);
                statement.setString(1, java.util.UUID.randomUUID().toString());
                statement.setString(2, id);
                statement.setInt(3, ordinal);
                statement.setString(4, citation.sourceType());
                statement.setString(5, citation.documentId());
                statement.setString(6, citation.fileName());
                if (citation.pageNumber() == null) statement.setNull(7, Types.INTEGER); else statement.setInt(7, citation.pageNumber());
                statement.setString(8, citation.chunkId());
                statement.setInt(9, citation.chunkIndex());
                statement.setString(10, citation.quote());
                statement.setDouble(11, citation.score());
                return statement;
            });
        }
        jdbc.update("""
                UPDATE chat_session SET updated_at = CURRENT_TIMESTAMP WHERE id =
                    (SELECT session_id FROM chat_message WHERE id = ?)
                """, id);
    }

    public void failAssistant(String id, String content, String model) {
        jdbc.update("UPDATE chat_message SET content = ?, status = 'FAILED', model = ? WHERE id = ? AND status = 'PENDING'",
                content, model, id);
    }

    public int completeAssistantCas(String id, String content, boolean refused, String model, List<Citation> citations,
                                    ChatUsage usage, long totalDurationMs, Long firstTokenDurationMs) {
        int changed = jdbc.update("""
                UPDATE chat_message SET content = ?, status = 'COMPLETED', refused = ?, model = ?,
                    prompt_tokens = ?, completion_tokens = ?, total_duration_ms = ?,
                    first_token_duration_ms = ?, model_attempts = ?
                WHERE id = ? AND status IN ('PENDING', 'RETRIEVING', 'GENERATING')
                """, content, refused, model, usage.promptTokens(), usage.completionTokens(), totalDurationMs,
                firstTokenDurationMs, usage.attempts(), id);
        if (changed == 0) return 0;
        insertCitations(id, citations);
        touchSessionByMessage(id);
        return 1;
    }

    public int cancelAssistant(String id, String content, long durationMs) {
        return jdbc.update("""
                UPDATE chat_message SET status = 'CANCELLED', content = ?, total_duration_ms = ?
                WHERE id = ? AND status IN ('PENDING', 'RETRIEVING', 'GENERATING')
                """, content, durationMs, id);
    }

    public int failAssistantCas(String id, String content, String model, long durationMs) {
        return jdbc.update("""
                UPDATE chat_message SET content = ?, status = 'FAILED', model = ?, total_duration_ms = ?
                WHERE id = ? AND status IN ('PENDING', 'RETRIEVING', 'GENERATING')
                """, content, model, durationMs, id);
    }

    public int transitionAssistant(String id, MessageStatus expected, MessageStatus next) {
        return jdbc.update("UPDATE chat_message SET status = ? WHERE id = ? AND status = ?",
                next.name(), id, expected.name());
    }

    public List<ChatMessage> findCompletedMessagesBefore(String sessionId, String currentUserMessageId) {
        return jdbc.query("""
                SELECT id, session_id, role, content, status, refused, model, created_at
                FROM chat_message
                WHERE session_id = ? AND status = 'COMPLETED'
                  AND created_at < (SELECT created_at FROM chat_message WHERE id = ?)
                ORDER BY created_at, id
                """, this::mapMessageWithoutCitations, sessionId, currentUserMessageId);
    }

    public int countUserMessages(String sessionId) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM chat_message WHERE session_id = ? AND role = 'USER'",
                Integer.class, sessionId);
        return value == null ? 0 : value;
    }

    public void updateSessionTitle(String sessionId, String title) {
        jdbc.update("UPDATE chat_session SET title = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?", title, sessionId);
    }

    public int deleteSession(String sessionId) {
        return jdbc.update("DELETE FROM chat_session WHERE id = ?", sessionId);
    }

    public StreamMetrics findMetrics(String messageId) {
        return jdbc.query("""
                SELECT prompt_tokens, completion_tokens, total_duration_ms,
                       first_token_duration_ms, model_attempts
                FROM chat_message WHERE id = ?
                """, (rs, row) -> {
            Long first = rs.getObject("first_token_duration_ms", Long.class);
            int prompt = rs.getInt("prompt_tokens"), completion = rs.getInt("completion_tokens");
            return new StreamMetrics(prompt, completion, prompt + completion, rs.getLong("total_duration_ms"),
                    first, rs.getInt("model_attempts"));
        }, messageId).stream().findFirst().orElseThrow();
    }

    private void insertCitations(String id, List<Citation> citations) {
        for (int index = 0; index < citations.size(); index++) {
            Citation citation = citations.get(index);
            int ordinal = index;
            jdbc.update(connection -> {
                var statement = connection.prepareStatement("""
                        INSERT INTO chat_citation (
                            id, message_id, ordinal_no, source_type, document_id, file_name,
                            page_number, chunk_id, chunk_index, content_snapshot, relevance_score
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """);
                statement.setString(1, java.util.UUID.randomUUID().toString());
                statement.setString(2, id); statement.setInt(3, ordinal); statement.setString(4, citation.sourceType());
                statement.setString(5, citation.documentId()); statement.setString(6, citation.fileName());
                if (citation.pageNumber() == null) statement.setNull(7, Types.INTEGER); else statement.setInt(7, citation.pageNumber());
                statement.setString(8, citation.chunkId()); statement.setInt(9, citation.chunkIndex());
                statement.setString(10, citation.quote()); statement.setDouble(11, citation.score());
                return statement;
            });
        }
    }

    private void touchSessionByMessage(String id) {
        jdbc.update("""
                UPDATE chat_session SET updated_at = CURRENT_TIMESTAMP WHERE id =
                    (SELECT session_id FROM chat_message WHERE id = ?)
                """, id);
    }

    public Optional<ChatMessage> findMessage(String id) {
        return jdbc.query("""
                        SELECT id, session_id, role, content, status, refused, model, created_at
                        FROM chat_message WHERE id = ?
                        """, this::mapMessageWithoutCitations, id).stream().findFirst().map(this::withCitations);
    }

    public Optional<String> findUserMessageId(String sessionId, String clientRequestId) {
        return jdbc.query("""
                        SELECT id FROM chat_message WHERE session_id = ? AND client_request_id = ? AND role = 'USER'
                        """, (rs, row) -> rs.getString(1), sessionId, clientRequestId).stream().findFirst();
    }

    public Optional<ChatMessage> findReply(String userMessageId) {
        return jdbc.query("""
                        SELECT id, session_id, role, content, status, refused, model, created_at
                        FROM chat_message WHERE reply_to_message_id = ?
                        """, this::mapMessageWithoutCitations, userMessageId).stream().findFirst().map(this::withCitations);
    }

    public List<ChatMessage> findMessages(String sessionId) {
        List<ChatMessage> messages = jdbc.query("""
                        SELECT id, session_id, role, content, status, refused, model, created_at
                        FROM chat_message WHERE session_id = ? ORDER BY created_at, id
                        """, this::mapMessageWithoutCitations, sessionId);
        return messages.stream().map(this::withCitations).toList();
    }

    public List<RetrievedChunk> resolveSearchHits(String knowledgeBaseId, List<VectorSearchHit> hits, int limit) {
        if (hits.isEmpty()) return List.of();
        Map<String, Double> scores = new HashMap<>();
        for (VectorSearchHit hit : hits) scores.merge(hit.chunkId(), hit.score(), Math::max);
        var parameters = new MapSqlParameterSource("ids", scores.keySet())
                .addValue("knowledgeBaseId", knowledgeBaseId);
        List<RetrievedChunk> chunks = namedJdbc.query("""
                SELECT c.id, c.document_id, d.file_name, c.page_number, c.chunk_index, c.content
                FROM document_chunk c
                JOIN kb_document d ON d.id = c.document_id
                WHERE c.id IN (:ids)
                  AND d.knowledge_base_id = :knowledgeBaseId
                  AND d.status = 'COMPLETED'
                  AND c.processing_version = d.processing_version
                """, parameters, (rs, row) -> new RetrievedChunk(
                rs.getString("id"), rs.getString("document_id"), rs.getString("file_name"),
                nullableInteger(rs, "page_number"), rs.getInt("chunk_index"), rs.getString("content"),
                scores.getOrDefault(rs.getString("id"), 0.0)));
        return chunks.stream().sorted((left, right) -> Double.compare(right.score(), left.score())).limit(limit).toList();
    }

    public List<RetrievedChunk> findCurrentChunks(String knowledgeBaseId) {
        return jdbc.query("""
                SELECT c.id,c.document_id,d.file_name,c.page_number,c.chunk_index,c.content
                FROM document_chunk c JOIN kb_document d ON d.id=c.document_id
                WHERE d.knowledge_base_id=? AND d.status='COMPLETED' AND c.processing_version=d.processing_version
                ORDER BY d.id,c.chunk_index
                """,(rs,row)->new RetrievedChunk(rs.getString(1),rs.getString(2),rs.getString(3),nullableInteger(rs,"page_number"),rs.getInt(5),rs.getString(6),0),knowledgeBaseId);
    }

    public List<RetrievedChunk> findNeighbors(String knowledgeBaseId,List<RetrievedChunk> seeds,int window) {
        if(seeds.isEmpty()||window<=0)return List.of();List<RetrievedChunk> all=findCurrentChunks(knowledgeBaseId);List<RetrievedChunk> result=new ArrayList<>();
        for(RetrievedChunk chunk:all)for(RetrievedChunk seed:seeds)if(chunk.documentId().equals(seed.documentId())&&Math.abs(chunk.chunkIndex()-seed.chunkIndex())<=window){result.add(chunk);break;}
        return result;
    }

    private ChatSession mapSession(ResultSet rs, int row) throws SQLException {
        return new ChatSession(rs.getString("id"), rs.getString("knowledge_base_id"), rs.getString("title"),
                instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private ChatMessage mapMessageWithoutCitations(ResultSet rs, int row) throws SQLException {
        String id = rs.getString("id");
        return new ChatMessage(id, rs.getString("session_id"), ChatRole.valueOf(rs.getString("role")),
                rs.getString("content"), MessageStatus.valueOf(rs.getString("status")), rs.getBoolean("refused"),
                rs.getString("model"), instant(rs, "created_at"), List.of(), safeMetrics(id));
    }

    private ChatMessage withCitations(ChatMessage message) {
        return new ChatMessage(message.id(), message.sessionId(), message.role(), message.content(), message.status(),
                message.refused(), message.model(), message.createdAt(), findCitations(message.id()), message.metrics());
    }

    private List<Citation> findCitations(String messageId) {
        return jdbc.query("""
                SELECT source_type, document_id, file_name, page_number, chunk_id, chunk_index,
                       content_snapshot, relevance_score
                FROM chat_citation WHERE message_id = ? ORDER BY ordinal_no
                """, (rs, row) -> new Citation(rs.getString("source_type"), rs.getString("document_id"),
                rs.getString("file_name"), nullableInteger(rs, "page_number"), rs.getString("chunk_id"),
                rs.getInt("chunk_index"), rs.getString("content_snapshot"), rs.getDouble("relevance_score")), messageId);
    }

    private Integer nullableInteger(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getTimestamp(column).toInstant();
    }

    private StreamMetrics safeMetrics(String messageId) {
        return findMetrics(messageId);
    }
}
