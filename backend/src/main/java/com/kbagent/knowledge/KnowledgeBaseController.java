package com.kbagent.knowledge;

import com.kbagent.common.api.ApiResponse;
import com.kbagent.common.web.RequestContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/knowledge-bases")
public class KnowledgeBaseController {

    private final KnowledgeBaseService service;

    public KnowledgeBaseController(KnowledgeBaseService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<KnowledgeBaseRecord>> create(
            @Valid @RequestBody CreateKnowledgeBaseRequest body,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(service.create(body), RequestContext.requestId(request)));
    }

    @GetMapping
    public ApiResponse<List<KnowledgeBaseRecord>> list(HttpServletRequest request) {
        return ApiResponse.success(service.list(), RequestContext.requestId(request));
    }

    @GetMapping("/{id}")
    public ApiResponse<KnowledgeBaseRecord> get(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(service.get(id), RequestContext.requestId(request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable String id, HttpServletRequest request) {
        service.delete(id);
        return ApiResponse.success(null, RequestContext.requestId(request));
    }
}
