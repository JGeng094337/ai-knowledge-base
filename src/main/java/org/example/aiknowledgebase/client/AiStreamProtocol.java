package org.example.aiknowledgebase.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.aiknowledgebase.common.BusinessException;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

/** 解析并跟踪Python Agent SSE是否以明确成功标记结束。 */
public class AiStreamProtocol {

    private enum State {
        EXPECT_METADATA,
        STREAMING,
        TERMINAL
    }

    public enum EventKind {
        METADATA,
        TOKEN,
        ERROR,
        DONE
    }

    public record Event(
            EventKind kind,
            AgentStreamMetadata metadata,
            String token,
            String errorMessage
    ) {
        private static Event metadata(AgentStreamMetadata metadata) {
            return new Event(EventKind.METADATA, metadata, null, null);
        }

        private static Event token(String token) {
            return new Event(EventKind.TOKEN, null, token, null);
        }

        private static Event error(String message) {
            return new Event(EventKind.ERROR, null, null, message);
        }

        private static Event done() {
            return new Event(EventKind.DONE, null, null, null);
        }
    }

    private final ObjectMapper objectMapper;
    private State state = State.EXPECT_METADATA;
    private boolean tokenSeen;
    private boolean done;
    private boolean error;

    public AiStreamProtocol(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Event accept(String data) {
        if (state == State.TERMINAL) {
            throw protocolError();
        }
        if ("[DONE]".equals(data)) {
            if (state != State.STREAMING || !tokenSeen) {
                throw protocolError();
            }
            done = true;
            state = State.TERMINAL;
            return Event.done();
        }
        try {
            JsonNode payload = objectMapper.readTree(data);
            String type = payload.path("type").asText("");
            return switch (type) {
                case "metadata" -> {
                    if (state != State.EXPECT_METADATA) {
                        throw protocolError();
                    }
                    state = State.STREAMING;
                    yield Event.metadata(metadata(payload));
                }
                case "token" -> {
                    if (state != State.STREAMING) {
                        throw protocolError();
                    }
                    String token = payload.path("token").asText("");
                    tokenSeen = tokenSeen || !token.isEmpty();
                    yield Event.token(token);
                }
                case "error" -> {
                    error = true;
                    state = State.TERMINAL;
                    String message = payload.path("message").asText("AI流式请求失败");
                    yield Event.error(message.isBlank() ? "AI流式请求失败" : message);
                }
                default -> throw protocolError();
            };
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "AI流式响应格式错误", exception);
        }
    }

    public void finishOnEof() {
        if (!done || error) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "AI流式响应未完整结束");
        }
    }

    private AgentStreamMetadata metadata(JsonNode payload) {
        String model = payload.path("model").asText("");
        String source = payload.path("source").asText("");
        if (model.isBlank() || !("llm".equals(source) || "rag".equals(source))) {
            throw protocolError();
        }
        List<Map<String, Object>> references = objectMapper.convertValue(
                payload.path("references"),
                new TypeReference<>() {
                }
        );
        return new AgentStreamMetadata(model, source, List.copyOf(references));
    }

    private BusinessException protocolError() {
        return new BusinessException(HttpStatus.BAD_GATEWAY, "AI流式响应格式错误");
    }
}
