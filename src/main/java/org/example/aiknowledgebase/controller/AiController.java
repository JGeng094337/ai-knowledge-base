package org.example.aiknowledgebase.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.aiknowledgebase.client.AiServiceClient;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.common.Result;
import org.example.aiknowledgebase.dto.*;
import org.example.aiknowledgebase.service.DocumentLifecycleService;
import org.example.aiknowledgebase.service.KnowledgeBaseService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/ai")
public class AiController {
    private final AiServiceClient aiServiceClient;
    private final KnowledgeBaseService knowledgeBaseService;
    private final DocumentLifecycleService documentLifecycleService;

    public AiController(AiServiceClient aiServiceClient,
                        KnowledgeBaseService knowledgeBaseService,
                        DocumentLifecycleService documentLifecycleService) {
        this.aiServiceClient = aiServiceClient;
        this.knowledgeBaseService = knowledgeBaseService;
        this.documentLifecycleService = documentLifecycleService;
    }

    @GetMapping("/health")
    public Result<AiHealthResponse> health() {
        return Result.success(aiServiceClient.health());
    }

    @PostMapping("/chat")
    public Result<AiChatResponse> chat(@Valid @RequestBody AiChatRequest body,
                                       HttpServletRequest request) {
        authorizeOptionalKnowledgeBase(body.kbId(), currentUserId(request));
        return Result.success(aiServiceClient.chat(body));
    }

    @PostMapping("/chat/rag")
    public Result<AiChatResponse> chatRag(@Valid @RequestBody AiChatRequest body,
                                          HttpServletRequest request) {
        Long userId = currentUserId(request);
        if (body.kbId() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "RAG问答必须提供kb_id");
        }
        knowledgeBaseService.requireOwnedById(body.kbId().longValue(), userId);
        return Result.success(aiServiceClient.chatRag(body));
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

    @PostMapping("/chat/stream")
    public SseEmitter chatStream(@Valid @RequestBody AiChatRequest body,
                                 HttpServletRequest request) {
        authorizeOptionalKnowledgeBase(body.kbId(), currentUserId(request));
        return aiServiceClient.chatStream(body);
    }

    private void authorizeOptionalKnowledgeBase(Integer kbId, Long userId) {
        if (kbId != null) {
            knowledgeBaseService.requireOwnedById(kbId.longValue(), userId);
        }
    }

    private Long currentUserId(HttpServletRequest request) {
        return (Long) request.getAttribute("userId");
    }
}
