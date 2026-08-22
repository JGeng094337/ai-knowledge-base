package org.example.aiknowledgebase.dto;

/** Java 发送给 Python Agent 的一条对话消息。 */
public record AgentMessage(String role, String content) {
}
