package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.dto.ConversationChatResponse;

/**
 * 完成一轮属于指定Conversation的AI问答。
 */
public interface ConversationChatService {

    ConversationChatResponse chat(Long conversationId, Long userId, String message);
}
