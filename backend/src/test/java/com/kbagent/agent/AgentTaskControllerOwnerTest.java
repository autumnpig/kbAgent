package com.kbagent.agent;

import com.kbagent.common.web.GlobalExceptionHandler;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AgentTaskControllerOwnerTest {
    @Test void aDifferentSignedCookieCannotReadAnotherOwnersTask()throws Exception{
        AgentTaskService service=mock(AgentTaskService.class);OwnerContext owners=new OwnerContext("kbagent_owner","0123456789abcdef-test-secret",false,java.time.Duration.ofDays(30));
        when(service.get("owner-b","task-a")).thenThrow(new com.kbagent.common.error.BusinessException(org.springframework.http.HttpStatus.NOT_FOUND,40450,"Agent 任务不存在"));
        MockMvc mvc=MockMvcBuilders.standaloneSetup(new AgentTaskController(service,owners)).setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(get("/api/v1/agents/platform-inspection-report/tasks/task-a").cookie(new Cookie("kbagent_owner",owners.issue("owner-b"))).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());verify(service).get("owner-b","task-a");
    }
}
