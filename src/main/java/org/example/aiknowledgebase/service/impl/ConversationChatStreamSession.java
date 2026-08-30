package org.example.aiknowledgebase.service.impl;

import org.example.aiknowledgebase.client.AgentStreamListener;
import org.example.aiknowledgebase.client.AgentStreamMetadata;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.ConversationStreamCompletedEvent;
import org.example.aiknowledgebase.dto.PreparedConversationChat;
import org.example.aiknowledgebase.dto.SavedMessagePair;
import org.example.aiknowledgebase.service.MessageService;
import org.springframework.util.StringUtils;

import java.util.concurrent.atomic.AtomicReference;

/** 累计一轮assistant流，并在上游完整结束后执行最终短事务。 */
public class ConversationChatStreamSession implements AgentStreamListener {

    private enum State {
        ACTIVE,
        COMMITTING,
        TERMINAL,
        CANCELLED
    }

    private final PreparedConversationChat prepared;
    private final MessageService messageService;
    private final ConversationStreamSink sink;
    private final StringBuilder answer = new StringBuilder();
    private final AtomicReference<State> state = new AtomicReference<>(State.ACTIVE);

    public ConversationChatStreamSession(
            PreparedConversationChat prepared,
            MessageService messageService,
            ConversationStreamSink sink
    ) {
        this.prepared = prepared;
        this.messageService = messageService;
        this.sink = sink;
    }

    @Override
    public void onMetadata(AgentStreamMetadata metadata) {
        ensureActive();
        sink.metadata(metadata);
    }

    @Override
    public void onToken(String token) {
        ensureActive();
        answer.append(token);
        sink.token(token);
    }

    @Override
    public void onDone() {
        if (!state.compareAndSet(State.ACTIVE, State.COMMITTING)) {
            throw new IllegalStateException("stream is not active");
        }
        SavedMessagePair saved;
        try {
            if (!StringUtils.hasText(answer)) {
                throw new BusinessException(org.springframework.http.HttpStatus.BAD_GATEWAY, "AI服务返回空回答");
            }
            saved = messageService.saveExchange(
                    prepared.conversationId(),
                    prepared.userId(),
                    prepared.currentMessage(),
                    answer.toString()
            );
        } catch (RuntimeException exception) {
            state.compareAndSet(State.COMMITTING, State.ACTIVE);
            throw exception;
        }
        // 数据已提交后，即使客户端此刻断开，也不能再把这一轮伪装成可回滚的业务失败。
        state.set(State.TERMINAL);
        sink.completed(new ConversationStreamCompletedEvent(
                prepared.conversationId(),
                saved.userMessage().getId(),
                saved.assistantMessage().getId()
        ));
        sink.done();
        sink.complete();
    }

    public void fail(Throwable failure) {
        if (!state.compareAndSet(State.ACTIVE, State.TERMINAL)) {
            return;
        }
        try {
            sink.error(safeMessage(failure));
        } finally {
            sink.complete();
        }
    }

    /** 客户端生命周期先结束时，禁止迟到的下游DONE进入保存阶段。 */
    public void cancel() {
        state.compareAndSet(State.ACTIVE, State.CANCELLED);
    }

    private void ensureActive() {
        if (state.get() != State.ACTIVE) {
            throw new IllegalStateException("stream is not active");
        }
    }

    private String safeMessage(Throwable failure) {
        if (failure instanceof BusinessException businessException) {
            return businessException.getMessage();
        }
        return "AI流式请求失败";
    }
}
