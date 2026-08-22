package org.example.aiknowledgebase.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.aiknowledgebase.common.BusinessException;
import org.springframework.http.HttpStatus;

/** 跟踪一条上游SSE响应是否以明确成功标记完整结束。 */
public class AiStreamProtocol {

    public enum EventKind {
        DATA,
        ERROR,
        DONE
    }

    private final ObjectMapper objectMapper;
    private boolean done;
    private boolean error;
    private String errorMessage = "AI流式响应失败";

    public AiStreamProtocol(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public EventKind accept(String data) {
        if ("[DONE]".equals(data)) {
            done = true;
            return EventKind.DONE;
        }
        if (isErrorPayload(data)) {
            error = true;
            return EventKind.ERROR;
        }
        return EventKind.DATA;
    }

    public String errorMessage() {
        return errorMessage;
    }

    public void finishOnEof() {
        if (!done || error) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "AI流式响应未完整结束");
        }
    }

    private boolean isErrorPayload(String data) {
        try {
            JsonNode payload = objectMapper.readTree(data);
            if (payload != null && payload.path("error").asBoolean(false)) {
                String message = payload.path("message").asText("");
                if (!message.isBlank()) {
                    errorMessage = message;
                }
                return true;
            }
        } catch (Exception ignored) {
            // 普通token可能不是JSON；只有明确error=true才按失败帧处理。
        }
        return false;
    }
}
