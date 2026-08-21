package org.example.aiknowledgebase.dto;

/**
 * Python /health 接口返回给 Java 后端的数据结构。
 *
 * 这个 DTO 主要用于联调：
 * Java 调用 Python /health 后，如果能拿到 status=ok，就说明两个服务之间的 HTTP 链路是通的。
 */
public record AiHealthResponse(
        /**
         * 服务状态，正常情况下为 ok。
         */
        String status,
        /**
         * 服务名称，正常情况下为 ai-service。
         */
        String service,
        /**
         * Python 服务返回响应的时间。
         */
        String timestamp
) {
}
