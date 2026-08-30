package org.example.aiknowledgebase.service;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface ConversationChatStreamService {

    SseEmitter stream(Long conversationId, Long userId, String message);
}
