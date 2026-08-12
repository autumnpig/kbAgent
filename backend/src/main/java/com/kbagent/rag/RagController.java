package com.kbagent.rag;

import com.kbagent.common.api.ApiResponse;
import com.kbagent.common.web.RequestContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class RagController {

    private final RagService service;

    public RagController(RagService service) {
        this.service = service;
    }

    @PostMapping("/knowledge-bases/{knowledgeBaseId}/sessions")
    public ResponseEntity<ApiResponse<ChatSession>> createSession(
            @PathVariable String knowledgeBaseId,
            @Valid @RequestBody CreateSessionRequest body,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                service.createSession(knowledgeBaseId, body), RequestContext.requestId(request)));
    }

    @GetMapping("/knowledge-bases/{knowledgeBaseId}/sessions")
    public ApiResponse<List<ChatSession>> listSessions(
            @PathVariable String knowledgeBaseId, HttpServletRequest request
    ) {
        return ApiResponse.success(service.listSessions(knowledgeBaseId), RequestContext.requestId(request));
    }

    @GetMapping("/sessions/{id}")
    public ApiResponse<SessionDetail> getSession(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(service.getSessionDetail(id), RequestContext.requestId(request));
    }

    @PostMapping("/sessions/{id}/questions")
    public ApiResponse<QuestionAnswer> ask(
            @PathVariable String id,
            @Valid @RequestBody AskQuestionRequest body,
            HttpServletRequest request
    ) {
        return ApiResponse.success(service.ask(id, body), RequestContext.requestId(request));
    }
}
