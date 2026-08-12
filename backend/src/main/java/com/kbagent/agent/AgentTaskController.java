package com.kbagent.agent;

import com.kbagent.common.api.ApiResponse;
import com.kbagent.common.web.RequestContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/agents/platform-inspection-report")
public class AgentTaskController {
    private final AgentTaskService service;private final OwnerContext owners;public AgentTaskController(AgentTaskService service,OwnerContext owners){this.service=service;this.owners=owners;}
    @GetMapping("/schema") public ApiResponse<com.fasterxml.jackson.databind.JsonNode> schema(HttpServletRequest r){return ApiResponse.success(service.schema(),RequestContext.requestId(r));}
    @PostMapping("/tasks") public ResponseEntity<ApiResponse<AgentTask>> create(@Valid @RequestBody CreateAgentTaskRequest body,HttpServletRequest r,jakarta.servlet.http.HttpServletResponse p){return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success(service.create(owners.resolve(r,p),body),RequestContext.requestId(r)));}
    @GetMapping("/tasks") public ApiResponse<List<AgentTask>> list(HttpServletRequest r,jakarta.servlet.http.HttpServletResponse p){return ApiResponse.success(service.list(owners.resolve(r,p)),RequestContext.requestId(r));}
    @GetMapping("/tasks/{id}") public ApiResponse<AgentTask> get(@PathVariable String id,HttpServletRequest r,jakarta.servlet.http.HttpServletResponse p){return ApiResponse.success(service.get(owners.resolve(r,p),id),RequestContext.requestId(r));}
    @PostMapping("/tasks/{id}/retry") public ResponseEntity<ApiResponse<AgentTask>> retry(@PathVariable String id,@RequestHeader(value="Idempotency-Key",required=false)String key,HttpServletRequest r,jakarta.servlet.http.HttpServletResponse p){return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success(service.retry(owners.resolve(r,p),id,key),RequestContext.requestId(r)));}
    @GetMapping("/tasks/{id}/download") public ApiResponse<AgentDownload> download(@PathVariable String id,HttpServletRequest r,jakarta.servlet.http.HttpServletResponse p){return ApiResponse.success(service.download(owners.resolve(r,p),id),RequestContext.requestId(r));}
}
