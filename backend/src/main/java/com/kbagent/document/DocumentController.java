package com.kbagent.document;

import com.kbagent.common.api.ApiResponse;
import com.kbagent.common.web.RequestContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class DocumentController {

    private final DocumentService service;

    public DocumentController(DocumentService service) {
        this.service = service;
    }

    @PostMapping(value = "/knowledge-bases/{knowledgeBaseId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<DocumentRecord>> upload(
            @PathVariable String knowledgeBaseId,
            @RequestPart("file") MultipartFile file,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.success(service.upload(knowledgeBaseId, file), RequestContext.requestId(request)));
    }

    @GetMapping("/knowledge-bases/{knowledgeBaseId}/documents")
    public ApiResponse<List<DocumentRecord>> list(
            @PathVariable String knowledgeBaseId,
            HttpServletRequest request
    ) {
        return ApiResponse.success(service.list(knowledgeBaseId), RequestContext.requestId(request));
    }

    @GetMapping("/documents/{id}")
    public ApiResponse<DocumentRecord> get(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(service.get(id), RequestContext.requestId(request));
    }

    @PostMapping("/documents/{id}/retry")
    public ApiResponse<DocumentRecord> retry(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(service.retry(id), RequestContext.requestId(request));
    }

    @DeleteMapping("/documents/{id}")
    public ApiResponse<Void> delete(@PathVariable String id, HttpServletRequest request) {
        service.delete(id);
        return ApiResponse.success(null, RequestContext.requestId(request));
    }
}
