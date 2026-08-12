package com.kbagent.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @ActiveProfiles("test")
class AgentTaskRepositoryIntegrationTest {
    @Autowired AgentTaskRepository repository;@Autowired JdbcTemplate jdbc;@Autowired ObjectMapper mapper;
    @BeforeEach void setup(){jdbc.update("DELETE FROM agent_task_job");jdbc.update("DELETE FROM agent_task");jdbc.update("DELETE FROM knowledge_base");jdbc.update("INSERT INTO knowledge_base(id,name,description) VALUES('kb-agent','Agent KB','test')");}
    @Test void claimIsCasAndOwnerBoundaryIsEnforced()throws Exception{
        var input=mapper.readTree("""
                {"platformName":"平台","inspectionDate":"2026-08-12","inspector":"甲","summary":"正常","issues":[]}
                """);
        repository.insert("task-a","owner-a","kb-agent","request-a",input,1,"model","prompt","kb-v",null);
        assertTrue(repository.find("task-a","owner-a").isPresent());assertTrue(repository.find("task-a","owner-b").isEmpty());
        assertEquals(1,repository.claim("task-a",1));assertEquals(0,repository.claim("task-a",1));
        assertEquals(AgentTaskStatus.EXECUTING,repository.findInternal("task-a").orElseThrow().status());
    }
}
