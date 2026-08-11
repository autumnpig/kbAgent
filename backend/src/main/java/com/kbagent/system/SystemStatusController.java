package com.kbagent.system;

import com.kbagent.common.api.ApiResponse;
import com.kbagent.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/system")
public class SystemStatusController {

    private final String version;

    public SystemStatusController(@Value("${kbagent.version:development}") String version) {
        this.version = version;
    }

    @GetMapping("/status")
    public ApiResponse<SystemStatus> status(HttpServletRequest request) {
        String requestId = String.valueOf(request.getAttribute(RequestIdFilter.REQUEST_ID_ATTRIBUTE));
        return ApiResponse.success(new SystemStatus("kbAgent API", version, "UP", Instant.now()), requestId);
    }

    public record SystemStatus(String service, String version, String status, Instant serverTime) {
    }
}
