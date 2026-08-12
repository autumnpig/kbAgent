package com.kbagent.document;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class DocumentRepository {

    private final JdbcTemplate jdbcTemplate;

    public DocumentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(DocumentRecord document) {
        jdbcTemplate.update(
                """
                        INSERT INTO kb_document (
                            id, knowledge_base_id, file_name, content_type, file_size, object_key,
                            status, processing_version, progress, chunk_count, error_message
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                document.id(), document.knowledgeBaseId(), document.fileName(), document.contentType(),
                document.fileSize(), document.objectKey(), document.status().name(), document.processingVersion(),
                document.progress(), document.chunkCount(), document.errorMessage()
        );
    }

    public Optional<DocumentRecord> findById(String id) {
        return jdbcTemplate.query(
                """
                        SELECT id, knowledge_base_id, file_name, content_type, file_size, object_key,
                               status, processing_version, progress, chunk_count, error_message,
                               created_at, updated_at
                        FROM kb_document WHERE id = ?
                        """,
                this::mapDocument,
                id
        ).stream().findFirst();
    }

    public List<DocumentRecord> findByKnowledgeBase(String knowledgeBaseId) {
        return jdbcTemplate.query(
                """
                        SELECT id, knowledge_base_id, file_name, content_type, file_size, object_key,
                               status, processing_version, progress, chunk_count, error_message,
                               created_at, updated_at
                        FROM kb_document WHERE knowledge_base_id = ? ORDER BY created_at DESC
                        """,
                this::mapDocument,
                knowledgeBaseId
        );
    }

    public void insertJob(String documentId, int processingVersion) {
        jdbcTemplate.update(
                "INSERT INTO document_job (document_id, processing_version, status) VALUES (?, ?, 'PENDING')",
                documentId, processingVersion
        );
    }

    public List<DocumentJob> findPendingJobs(int limit) {
        return jdbcTemplate.query(
                """
                        SELECT id, document_id, processing_version, attempts
                        FROM document_job
                        WHERE status = 'PENDING' AND next_attempt_at <= CURRENT_TIMESTAMP
                        ORDER BY id LIMIT ?
                        """,
                (resultSet, rowNumber) -> new DocumentJob(
                        resultSet.getLong("id"),
                        resultSet.getString("document_id"),
                        resultSet.getInt("processing_version"),
                        resultSet.getInt("attempts")
                ),
                limit
        );
    }

    public void markJobDispatched(long id) {
        jdbcTemplate.update(
                "UPDATE document_job SET status = 'DISPATCHED', updated_at = CURRENT_TIMESTAMP WHERE id = ? AND status = 'PENDING'",
                id
        );
    }

    public void rescheduleJob(long id, int attempts, String error, Instant nextAttempt) {
        jdbcTemplate.update(
                """
                        UPDATE document_job
                        SET attempts = ?, last_error = ?, next_attempt_at = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ? AND status = 'PENDING'
                        """,
                attempts, abbreviate(error, 2000), java.sql.Timestamp.from(nextAttempt), id
        );
    }

    public void markJobFailed(DocumentJob job, String error) {
        String message = abbreviate(error, 2000);
        jdbcTemplate.update(
                "UPDATE document_job SET status = 'FAILED', attempts = ?, last_error = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                job.attempts() + 1, message, job.id()
        );
        jdbcTemplate.update(
                """
                        UPDATE kb_document SET status = 'FAILED', error_message = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ? AND processing_version = ? AND status = 'PENDING'
                        """,
                "任务投递失败: " + message, job.documentId(), job.processingVersion()
        );
    }

    public int claimProcessing(String id, int processingVersion) {
        return jdbcTemplate.update(
                """
                        UPDATE kb_document
                        SET status = 'PROCESSING', progress = 10, error_message = NULL, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ? AND processing_version = ? AND status = 'PENDING'
                        """,
                id, processingVersion
        );
    }

    public void updateProgress(String id, int processingVersion, int progress) {
        jdbcTemplate.update(
                """
                        UPDATE kb_document SET progress = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ? AND processing_version = ? AND status = 'PROCESSING'
                        """,
                progress, id, processingVersion
        );
    }

    public void replaceChunks(String documentId, int processingVersion, List<DocumentChunk> chunks) {
        jdbcTemplate.update(
                "DELETE FROM document_chunk WHERE document_id = ? AND processing_version = ?",
                documentId, processingVersion
        );
        jdbcTemplate.batchUpdate(
                """
                        INSERT INTO document_chunk (
                            id, document_id, processing_version, chunk_index, page_number, content, token_count
                        ) VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                chunks,
                100,
                (statement, chunk) -> {
                    statement.setString(1, chunk.id());
                    statement.setString(2, chunk.documentId());
                    statement.setInt(3, chunk.processingVersion());
                    statement.setInt(4, chunk.chunkIndex());
                    if (chunk.pageNumber() == null) {
                        statement.setNull(5, Types.INTEGER);
                    } else {
                        statement.setInt(5, chunk.pageNumber());
                    }
                    statement.setString(6, chunk.content());
                    statement.setInt(7, chunk.tokenCount());
                }
        );
    }

    public List<DocumentChunk> findChunks(String documentId) {
        return jdbcTemplate.query(
                """
                        SELECT id, document_id, processing_version, chunk_index, page_number, content, token_count
                        FROM document_chunk WHERE document_id = ? ORDER BY processing_version DESC, chunk_index
                        """,
                (resultSet, rowNumber) -> new DocumentChunk(
                        resultSet.getString("id"),
                        resultSet.getString("document_id"),
                        resultSet.getInt("processing_version"),
                        resultSet.getInt("chunk_index"),
                        nullableInteger(resultSet, "page_number"),
                        resultSet.getString("content"),
                        resultSet.getInt("token_count")
                ),
                documentId
        );
    }

    public void markCompleted(String id, int processingVersion, int chunkCount) {
        jdbcTemplate.update(
                """
                        UPDATE kb_document
                        SET status = 'COMPLETED', progress = 100, chunk_count = ?, error_message = NULL,
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ? AND processing_version = ?
                        """,
                chunkCount, id, processingVersion
        );
    }

    public void markFailed(String id, int processingVersion, String error) {
        jdbcTemplate.update(
                """
                        UPDATE kb_document
                        SET status = 'FAILED', error_message = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ? AND processing_version = ?
                        """,
                abbreviate(error, 2000), id, processingVersion
        );
    }

    public int prepareRetry(String id, int expectedVersion) {
        return jdbcTemplate.update(
                """
                        UPDATE kb_document
                        SET status = 'PENDING', processing_version = processing_version + 1,
                            progress = 0, chunk_count = 0, error_message = NULL, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ? AND processing_version = ? AND status = 'FAILED'
                        """,
                id, expectedVersion
        );
    }

    public int markDeleting(String id) {
        return jdbcTemplate.update(
                """
                        UPDATE kb_document SET status = 'DELETING', updated_at = CURRENT_TIMESTAMP
                        WHERE id = ? AND status IN ('PENDING', 'COMPLETED', 'FAILED', 'DELETE_FAILED')
                        """,
                id
        );
    }

    public void markDeleteFailed(String id, String error) {
        jdbcTemplate.update(
                "UPDATE kb_document SET status = 'DELETE_FAILED', error_message = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                abbreviate(error, 2000), id
        );
    }

    public void delete(String id) {
        jdbcTemplate.update("DELETE FROM kb_document WHERE id = ?", id);
    }

    private DocumentRecord mapDocument(ResultSet resultSet, int rowNumber) throws SQLException {
        return new DocumentRecord(
                resultSet.getString("id"),
                resultSet.getString("knowledge_base_id"),
                resultSet.getString("file_name"),
                resultSet.getString("content_type"),
                resultSet.getLong("file_size"),
                resultSet.getString("object_key"),
                DocumentStatus.valueOf(resultSet.getString("status")),
                resultSet.getInt("processing_version"),
                resultSet.getInt("progress"),
                resultSet.getInt("chunk_count"),
                resultSet.getString("error_message"),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getTimestamp("updated_at").toInstant()
        );
    }

    private Integer nullableInteger(ResultSet resultSet, String column) throws SQLException {
        int value = resultSet.getInt(column);
        return resultSet.wasNull() ? null : value;
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
