package org.example.aiknowledgebase.dto;

/** 服务端完成归属、知识库和历史解析后的可信聊天上下文。 */
public record PreparedConversationChat(
        Long conversationId,
        Long userId,
        String currentMessage,
        AgentChatRequest agentRequest
) {
}
