package com.kbagent.knowledge;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Repository
public class KnowledgeBaseRepository {

    private final JdbcTemplate jdbcTemplate;

    public KnowledgeBaseRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(String id, String name, String description) {
        jdbcTemplate.update(
                "INSERT INTO knowledge_base (id, name, description) VALUES (?, ?, ?)",
                id, name, description
        );
    }

    public List<KnowledgeBaseRecord> findAll() {
        return jdbcTemplate.query(
                "SELECT id, name, description, created_at, updated_at FROM knowledge_base ORDER BY created_at DESC",
                this::map
        );
    }

    public Optional<KnowledgeBaseRecord> findById(String id) {
        return jdbcTemplate.query(
                "SELECT id, name, description, created_at, updated_at FROM knowledge_base WHERE id = ?",
                this::map,
                id
        ).stream().findFirst();
    }

    public int countDocuments(String id) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM kb_document WHERE knowledge_base_id = ?",
                Integer.class,
                id
        );
        return count == null ? 0 : count;
    }

    public int countSessions(String id) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chat_session WHERE knowledge_base_id = ?",
                Integer.class,
                id
        );
        return count == null ? 0 : count;
    }

    public int delete(String id) {
        return jdbcTemplate.update("DELETE FROM knowledge_base WHERE id = ?", id);
    }

    private KnowledgeBaseRecord map(ResultSet resultSet, int rowNumber) throws SQLException {
        return new KnowledgeBaseRecord(
                resultSet.getString("id"),
                resultSet.getString("name"),
                resultSet.getString("description"),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getTimestamp("updated_at").toInstant()
        );
    }
}
