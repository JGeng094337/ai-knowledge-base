package org.example.aiknowledgebase.service.impl;

import org.example.aiknowledgebase.client.AiServiceClient;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.PreparedConversationChat;
import org.example.aiknowledgebase.service.ConversationChatStreamService;
import org.example.aiknowledgebase.service.MessageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

/** 编排Conversation级SSE：可信上下文、Agent流、完整答案和最终持久化。 */
@Service
public class ConversationChatStreamServiceImpl implements ConversationChatStreamService {

    private static final Logger log = LoggerFactory.getLogger(ConversationChatStreamServiceImpl.class);

    private final ConversationChatContextService contextService;
    private final MessageService messageService;
    private final AiServiceClient aiServiceClient;
    private final AsyncTaskExecutor streamExecutor;

    public ConversationChatStreamServiceImpl(
            ConversationChatContextService contextService,
            MessageService messageService,
            AiServiceClient aiServiceClient,
            @Qualifier("conversationStreamExecutor") AsyncTaskExecutor streamExecutor
    ) {
        this.contextService = contextService;
        this.messageService = messageService;
        this.aiServiceClient = aiServiceClient;
        this.streamExecutor = streamExecutor;
    }

    @Override
    public SseEmitter stream(Long conversationId, Long userId, String message) {
        PreparedConversationChat prepared = contextService.prepare(conversationId, userId, message);
        SseEmitter emitter = new SseEmitter(0L);
        ConversationChatStreamSession session = new ConversationChatStreamSession(
                prepared,
                messageService,
                new SseConversationStreamSink(emitter)
        );
        AtomicReference<Future<?>> taskReference = new AtomicReference<>();
        Runnable cancelTask = () -> {
            session.cancel();
            Future<?> task = taskReference.get();
            if (task != null && !task.isDone()) {
                task.cancel(true);
            }
        };
        emitter.onCompletion(cancelTask);
        emitter.onTimeout(cancelTask);
        emitter.onError(ignored -> cancelTask.run());
        try {
            Future<?> task = streamExecutor.submit(() -> runStream(conversationId, prepared, session));
            taskReference.set(task);
        } catch (TaskRejectedException exception) {
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AI流式服务繁忙，请稍后重试",
                    exception
            );
        }
        return emitter;
    }

    private void runStream(
            Long conversationId,
            PreparedConversationChat prepared,
            ConversationChatStreamSession session
    ) {
        try {
            aiServiceClient.agentChatStream(prepared.agentRequest(), session);
        } catch (Exception exception) {
            log.error("Conversation Agent SSE处理失败，conversationId={}", conversationId, exception);
            try {
                session.fail(exception);
            } catch (Exception sendFailure) {
                log.debug("SSE客户端可能已经断开，conversationId={}", conversationId, sendFailure);
            }
        }
    }
}
