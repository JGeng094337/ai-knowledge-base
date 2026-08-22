package org.example.aiknowledgebase.dto;

import java.util.List;
import java.util.Map;

/**
 * 一轮对话成功后的公开响应。
 */
public record ConversationChatResponse(
        Long conversationId,
        Long userMessageId,
        Long assistantMessageId,
        String answer,
        String model,
        String source,
        List<Map<String, Object>> references,
        String timestamp
) {
}
