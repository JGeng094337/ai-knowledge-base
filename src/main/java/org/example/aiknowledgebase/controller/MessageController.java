package org.example.aiknowledgebase.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.aiknowledgebase.common.Result;
import org.example.aiknowledgebase.dto.MessageAppendRequest;
import org.example.aiknowledgebase.entity.Message;
import org.example.aiknowledgebase.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 消息 Controller。
 *
 * <p>KNOWLEDGE_POINT：message 必须挂在 conversation 下面，不能脱离对话单独存在。</p>
 */
@RestController
@RequestMapping("/api/messages")
public class MessageController {

    @Autowired
    private MessageService messageService;

    /**
     * 往对话中追加一条消息。
     *
     * <p>请求示例：POST /api/messages</p>
     * <pre>
     * {
     *   "conversationId": 1,
     *   "role": "user",
     *   "content": "什么是 RAG？"
     * }
     * </pre>
     */
    @PostMapping
    public Result<Message> append(@Valid @RequestBody MessageAppendRequest body,
                                  HttpServletRequest request) {
        Long userId = getCurrentUserId(request);
        Message message = new Message();
        message.setConversationId(body.conversationId());
        message.setRole(body.role());
        message.setContent(body.content());
        return Result.success(messageService.append(message, userId));
    }

    /**
     * 查询某个对话下的消息列表。
     */
    @GetMapping("/conversation/{conversationId}")
    public Result<List<Message>> listByConversationId(@PathVariable Long conversationId,
                                                      HttpServletRequest request) {
        Long userId = getCurrentUserId(request);
        return Result.success(messageService.listByConversationId(conversationId, userId));
    }

    private Long getCurrentUserId(HttpServletRequest request) {
        return (Long) request.getAttribute("userId");
    }
}
