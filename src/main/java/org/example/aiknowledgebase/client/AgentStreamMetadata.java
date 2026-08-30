package org.example.aiknowledgebase.client;

import java.util.List;
import java.util.Map;

/** Python Agent流开始时提供的模型、路由来源和引用。 */
public record AgentStreamMetadata(
        String model,
        String source,
        List<Map<String, Object>> references
) {
}
