package org.example.aiknowledgebase.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** Java 调用 Python /agent/chat 的内部请求。 */
public record AgentChatRequest(
        List<AgentMessage> messages,
        @JsonProperty("kb_id") Long kbId
) {
}
