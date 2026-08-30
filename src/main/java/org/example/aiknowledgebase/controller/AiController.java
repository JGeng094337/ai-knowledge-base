package org.example.aiknowledgebase.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.aiknowledgebase.client.AiServiceClient;
import org.example.aiknowledgebase.common.Result;
import org.example.aiknowledgebase.dto.*;
import org.example.aiknowledgebase.service.DocumentLifecycleService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
public class AiController {
    private final AiServiceClient aiServiceClient;
    private final DocumentLifecycleService documentLifecycleService;

    public AiController(AiServiceClient aiServiceClient,
                        DocumentLifecycleService documentLifecycleService) {
        this.aiServiceClient = aiServiceClient;
        this.documentLifecycleService = documentLifecycleService;
    }

    @GetMapping("/health")
    public Result<AiHealthResponse> health() {
        return Result.success(aiServiceClient.health());
    }

    @PostMapping("/documents/process")
    public Result<DocumentProcessResponse> processDocument(
            @Valid @RequestBody DocumentProcessRequest body,
            HttpServletRequest request) {
        return Result.success(documentLifecycleService.processDocument(
                body.documentId(),
                body.kbId().longValue(),
                currentUserId(request)
        ));
    }

    private Long currentUserId(HttpServletRequest request) {
        return (Long) request.getAttribute("userId");
    }
}
