package org.example.aiknowledgebase.service.impl;

import org.example.aiknowledgebase.client.AgentStreamMetadata;
import org.example.aiknowledgebase.dto.ConversationStreamCompletedEvent;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;

/** 把业务流事件编码成前端可消费的命名SSE事件。 */
public class SseConversationStreamSink implements ConversationStreamSink {

    private final SseEmitter emitter;

    public SseConversationStreamSink(SseEmitter emitter) {
        this.emitter = emitter;
    }

    @Override
    public void metadata(AgentStreamMetadata metadata) {
        send(SseEmitter.event().name("metadata").data(metadata));
    }

    @Override
    public void token(String token) {
        send(SseEmitter.event().name("token").data(Map.of("token", token)));
    }

    @Override
    public void completed(ConversationStreamCompletedEvent event) {
        send(SseEmitter.event().name("completed").data(event));
    }

    @Override
    public void error(String message) {
        send(SseEmitter.event().name("error").data(Map.of("message", message)));
    }

    @Override
    public void done() {
        send(SseEmitter.event().data("[DONE]"));
    }

    @Override
    public void complete() {
        emitter.complete();
    }

    private void send(SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException exception) {
            throw new IllegalStateException("SSE事件发送失败", exception);
        }
    }
}
