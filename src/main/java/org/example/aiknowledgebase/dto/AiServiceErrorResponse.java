package org.example.aiknowledgebase.dto;

/** Python AI 服务的稳定错误响应结构。 */
public record AiServiceErrorResponse(
        boolean error,
        String code,
        String message,
        String detail
) {
}
