package org.example.aiknowledgebase.dto;

import java.util.List;
import java.util.Map;

/** Python /agent/chat 返回给 Java 的内部响应。 */
public record AgentChatResponse(
        String answer,
        String model,
        String source,
        List<Map<String, Object>> references,
        String timestamp
) {
}
