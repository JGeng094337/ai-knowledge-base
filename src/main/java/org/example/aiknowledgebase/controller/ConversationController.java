package org.example.aiknowledgebase.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.aiknowledgebase.common.Result;
import org.example.aiknowledgebase.dto.ConversationChatRequest;
import org.example.aiknowledgebase.dto.ConversationChatResponse;
import org.example.aiknowledgebase.dto.ConversationCreateRequest;
import org.example.aiknowledgebase.dto.ConversationDetailResponse;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.service.ConversationChatService;
import org.example.aiknowledgebase.service.ConversationChatStreamService;
import org.example.aiknowledgebase.service.ConversationService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 对话 Controller。
 *
 * <p>KNOWLEDGE_POINT：本 Controller 的路径是 /api/conversations，会被 JwtInterceptor 拦截。</p>
 * <p>
 * 因为 WebMvcConfig 只放行了登录、注册、AI 健康检查和接口文档，
 * 所以访问这里的接口必须带 Authorization: Bearer xxx。
 * </p>
 */
@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService conversationService;
    private final ConversationChatService conversationChatService;
    private final ConversationChatStreamService conversationChatStreamService;

    public ConversationController(ConversationService conversationService,
                                  ConversationChatService conversationChatService,
                                  ConversationChatStreamService conversationChatStreamService) {
        this.conversationService = conversationService;
        this.conversationChatService = conversationChatService;
        this.conversationChatStreamService = conversationChatStreamService;
    }

    /**
     * 创建对话。
     *
     * <p>请求示例：POST /api/conversations</p>
     * <pre>
     * {
     *   "kbId": 1,
     *   "title": "Spring Boot 学习问答"
     * }
     * </pre>
     */
    @PostMapping
    public Result<Conversation> create(@Valid @RequestBody ConversationCreateRequest body,
                                       HttpServletRequest request) {
        Long userId = getCurrentUserId(request);
        Conversation conversation = new Conversation();
        conversation.setKbId(body.kbId());
        conversation.setTitle(body.title());
        return Result.success(conversationService.create(conversation, userId));
    }

    /**
     * 查询当前用户的对话列表。
     */
    @GetMapping
    public Result<Page<Conversation>> list(HttpServletRequest request,
                                           @RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "10") int size) {
        Long userId = getCurrentUserId(request);
        return Result.success(conversationService.listByUserId(userId, page, size));
    }

    /**
     * 查询单个对话详情，包含消息列表。
     */
    @GetMapping("/{id}")
    public Result<ConversationDetailResponse> detail(@PathVariable Long id, HttpServletRequest request) {
        Long userId = getCurrentUserId(request);
        return Result.success(conversationService.getDetail(id, userId));
    }

    /**
     * 在指定对话中发送当前用户的一条问题。
     *
     * 对话归属、可信知识库、历史消息和AI回答持久化均由业务层处理。
     */
    @PostMapping("/{id}/chat")
    public Result<ConversationChatResponse> chat(
            @PathVariable Long id,
            @Valid @RequestBody ConversationChatRequest body,
            HttpServletRequest request) {
        return Result.success(conversationChatService.chat(
                id,
                getCurrentUserId(request),
                body.message()
        ));
    }

    /** 在指定Conversation中执行带历史、LangGraph路由和成功持久化的流式问答。 */
    @PostMapping(value = "/{id}/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(
            @PathVariable Long id,
            @Valid @RequestBody ConversationChatRequest body,
            HttpServletRequest request) {
        return conversationChatStreamService.stream(
                id,
                getCurrentUserId(request),
                body.message()
        );
    }

    /**
     * 删除对话。
     *
     * <p>KNOWLEDGE_POINT：当前是逻辑删除，不是真正 DELETE 数据。</p>
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, HttpServletRequest request) {
        Long userId = getCurrentUserId(request);
        conversationService.delete(id, userId);
        return Result.success();
    }

    /**
     * 从请求上下文中取当前登录用户 ID。
     *
     * <p>KNOWLEDGE_POINT：这个值来自 JwtInterceptor，不来自前端 JSON。</p>
     */
    private Long getCurrentUserId(HttpServletRequest request) {
        return (Long) request.getAttribute("userId");
    }
}
