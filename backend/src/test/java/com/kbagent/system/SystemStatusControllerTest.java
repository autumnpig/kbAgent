package com.kbagent.system;

import com.kbagent.common.web.GlobalExceptionHandler;
import com.kbagent.common.web.RequestIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SystemStatusController.class)
@Import({RequestIdFilter.class, GlobalExceptionHandler.class})
@ActiveProfiles("test")
class SystemStatusControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsStatusAndRequestId() throws Exception {
        mockMvc.perform(get("/api/v1/system/status"))
                .andExpect(status().isOk())
                .andExpect(header().exists(RequestIdFilter.REQUEST_ID_HEADER))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.service").value("kbAgent API"))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    void returnsStructuredNotFoundResponse() throws Exception {
        mockMvc.perform(get("/api/v1/not-found")
                        .header(RequestIdFilter.REQUEST_ID_HEADER, "acceptance-request-001"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(RequestIdFilter.REQUEST_ID_HEADER, "acceptance-request-001"))
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("请求的资源不存在"))
                .andExpect(jsonPath("$.requestId").value("acceptance-request-001"));
    }
}
