package com.kbagent.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class AgentTaskRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public AgentTaskRepository(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    public void insert(String id, String owner, String knowledgeBaseId, String requestId, JsonNode input,
                       int version, String model, String prompt, String kbVersion, String retryOf) {
        jdbc.update("""
                INSERT INTO agent_task (id,owner_id,agent_type,knowledge_base_id,client_request_id,input_json,
                status,progress,stage,run_version,model,prompt_version,knowledge_base_version,retry_of_task_id)
                VALUES (?,?,?,?,?,?,'PENDING',0,'QUEUED',?,?,?,?,?)
                """, id, owner, "PLATFORM_INSPECTION_REPORT", knowledgeBaseId, requestId, input.toString(),
                version, model, prompt, kbVersion, retryOf);
        jdbc.update("INSERT INTO agent_task_job (task_id,run_version,status) VALUES (?,?,'PENDING')", id, version);
    }
    public Optional<AgentTask> find(String id, String owner) {
        return jdbc.query("SELECT * FROM agent_task WHERE id=? AND owner_id=?", this::map, id, owner).stream().findFirst();
    }
    public Optional<AgentTask> findByRequest(String owner, String requestId) {
        return jdbc.query("SELECT * FROM agent_task WHERE owner_id=? AND client_request_id=?", this::map, owner, requestId).stream().findFirst();
    }
    public List<AgentTask> list(String owner) { return jdbc.query("SELECT * FROM agent_task WHERE owner_id=? ORDER BY created_at DESC", this::map, owner); }
    public Optional<AgentTask> findInternal(String id) { return jdbc.query("SELECT * FROM agent_task WHERE id=?", this::map, id).stream().findFirst(); }
    public String knowledgeBaseVersion(String knowledgeBaseId) {
        return jdbc.query("""
                SELECT COUNT(*) AS document_count, MAX(updated_at) AS latest_update,
                       COALESCE(MAX(processing_version), 0) AS latest_processing_version
                FROM kb_document WHERE knowledge_base_id=? AND status='COMPLETED'
                """, rs -> {
            rs.next(); Timestamp latest=rs.getTimestamp("latest_update");
            return "documents="+rs.getLong("document_count")+";latest="+(latest==null?"none":latest.toInstant())+
                    ";processingVersion="+rs.getInt("latest_processing_version");
        }, knowledgeBaseId);
    }
    public String resultKey(String id, String owner) {
        return jdbc.query("SELECT result_object_key FROM agent_task WHERE id=? AND owner_id=? AND status='DONE'",
                (rs,row)->rs.getString(1), id, owner).stream().findFirst().orElse(null);
    }
    public int claim(String id, int version) {
        return jdbc.update("""
                UPDATE agent_task SET status='EXECUTING',progress=5,stage='VALIDATING',started_at=CURRENT_TIMESTAMP,error_message=NULL
                WHERE id=? AND run_version=? AND status='PENDING'
                """, id, version);
    }
    public void progress(String id, int version, int progress, String stage) {
        jdbc.update("UPDATE agent_task SET progress=?,stage=? WHERE id=? AND run_version=? AND status='EXECUTING'", progress, stage, id, version);
    }
    public int complete(String id, int version, String key, String file) {
        return jdbc.update("""
                UPDATE agent_task SET status='DONE',progress=100,stage='DONE',result_object_key=?,result_file_name=?,
                completed_at=CURRENT_TIMESTAMP WHERE id=? AND run_version=? AND status='EXECUTING'
                """, key, file, id, version);
    }
    public void fail(String id, int version, String error) {
        jdbc.update("""
                UPDATE agent_task SET status='FAILED',stage='FAILED',error_message=?,completed_at=CURRENT_TIMESTAMP
                WHERE id=? AND run_version=? AND status='EXECUTING'
                """, truncate(error), id, version);
    }
    public List<AgentTaskJob> pendingJobs(int limit) {
        return jdbc.query("SELECT id,task_id,run_version,attempts,next_attempt_at FROM agent_task_job WHERE status='PENDING' AND next_attempt_at<=CURRENT_TIMESTAMP ORDER BY id LIMIT ?",
                (rs,row)->new AgentTaskJob(rs.getLong(1),rs.getString(2),rs.getInt(3),rs.getInt(4),rs.getTimestamp(5).toInstant()), limit);
    }
    public void dispatched(long id) { jdbc.update("UPDATE agent_task_job SET status='DISPATCHED',attempts=attempts+1 WHERE id=? AND status='PENDING'", id); }
    public void reschedule(long id, int attempts, String error, Instant next) {
        jdbc.update("UPDATE agent_task_job SET attempts=?,last_error=?,next_attempt_at=? WHERE id=? AND status='PENDING'", attempts, truncate(error), Timestamp.from(next), id);
    }
    public void failJob(long id, String error) { jdbc.update("UPDATE agent_task_job SET status='FAILED',last_error=? WHERE id=?", truncate(error), id); }
    public void failPendingTask(String taskId, int version, String error) {
        jdbc.update("UPDATE agent_task SET status='FAILED',stage='DISPATCH_FAILED',error_message=?,completed_at=CURRENT_TIMESTAMP WHERE id=? AND run_version=? AND status='PENDING'",
                truncate(error), taskId, version);
    }

    private AgentTask map(ResultSet rs, int row) throws SQLException {
        try {
            return new AgentTask(rs.getString("id"),rs.getString("owner_id"),rs.getString("agent_type"),rs.getString("knowledge_base_id"),
                    mapper.readTree(rs.getString("input_json")),AgentTaskStatus.valueOf(rs.getString("status")),rs.getInt("progress"),rs.getString("stage"),
                    rs.getInt("run_version"),rs.getString("model"),rs.getString("prompt_version"),rs.getString("knowledge_base_version"),
                    rs.getString("result_file_name"),rs.getString("error_message"),rs.getString("retry_of_task_id"),instant(rs,"created_at"),
                    instant(rs,"started_at"),instant(rs,"completed_at"),instant(rs,"updated_at"));
        } catch (JsonProcessingException exception) { throw new SQLException("Invalid task JSON", exception); }
    }
    private Instant instant(ResultSet rs,String column)throws SQLException { Timestamp value=rs.getTimestamp(column); return value==null?null:value.toInstant(); }
    private String truncate(String value) { if(value==null)return null; return value.length()<=2000?value:value.substring(0,2000); }
}
