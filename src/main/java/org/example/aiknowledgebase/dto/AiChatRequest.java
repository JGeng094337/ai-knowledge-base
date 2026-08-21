package org.example.aiknowledgebase.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

/**
 * Java 后端接收聊天请求时使用的 DTO。
 *
 * DTO 可以理解成“接口传输数据专用对象”：
 * - Controller 用它接收前端传来的 JSON。
 * - AiServiceClient 也会把它作为请求体转发给 Python /chat。
 *
 * record 是 Java 的简化数据类写法，会自动生成构造方法、getter、equals、hashCode、toString。
 */
public record AiChatRequest(
        /**
         * 用户输入的问题。
         *
         * @NotBlank 表示这个字段不能为空，也不能只是空格。
         * 例如 {"message": ""} 或 {"message": "   "} 都会校验失败。
         */
        @NotBlank(message = "message cannot be blank")
        @JsonProperty("message")
        String message,

        /**
         * 可选知识库 ID。
         *
         * 不传：Python /chat 直接调用 LLM。
         * 传入：Python /chat 会转到 RAG 链路。
         *
         * Java 字段名习惯用 kbId，Python 接口字段名使用 kb_id，
         * 所以这里用 @JsonProperty 做 JSON 字段名映射。
        */
        @Positive(message = "kb_id必须大于0")
        @JsonProperty("kb_id")
        Integer kbId
) {
}
