package org.example.aiknowledgebase.dto;

/** SSE问答已成功持久化后的最终业务事件。 */
public record ConversationStreamCompletedEvent(
        Long conversationId,
        Long userMessageId,
        Long assistantMessageId
) {
}
