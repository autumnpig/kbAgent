package com.kbagent.document;

import com.kbagent.common.api.ApiResponse;
import com.kbagent.common.web.RequestContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/dev/documents")
public class DocumentDebugController {

    private final DocumentService service;

    public DocumentDebugController(DocumentService service) {
        this.service = service;
    }

    @GetMapping("/{id}/chunks")
    public ApiResponse<List<DocumentChunk>> chunks(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(service.chunks(id), RequestContext.requestId(request));
    }
}
