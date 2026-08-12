package com.kbagent.system;

import com.kbagent.common.web.GlobalExceptionHandler;
import com.kbagent.common.web.RequestIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SystemStatusController.class)
@Import({RequestIdFilter.class, GlobalExceptionHandler.class, SystemStatusControllerTest.JsonBodyTestController.class})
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
    void allowsTheLoopbackDevelopmentOrigin() throws Exception {
        mockMvc.perform(get("/api/v1/system/status")
                        .header("Origin", "http://127.0.0.1:5173"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://127.0.0.1:5173"));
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

    @Test
    void returnsBadRequestForUnreadableJson() throws Exception {
        mockMvc.perform(post("/test/read-json")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求内容格式不正确"));
    }


    @RestController
    static class JsonBodyTestController {

        @PostMapping("/test/read-json")
        Map<String, Object> read(@RequestBody Map<String, Object> body) {
            return body;
        }
    }
}
