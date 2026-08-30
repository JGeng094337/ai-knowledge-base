package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.client.AgentStreamMetadata;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.AgentChatRequest;
import org.example.aiknowledgebase.dto.AgentMessage;
import org.example.aiknowledgebase.dto.PreparedConversationChat;
import org.example.aiknowledgebase.dto.SavedMessagePair;
import org.example.aiknowledgebase.entity.Message;
import org.example.aiknowledgebase.service.impl.ConversationChatStreamSession;
import org.example.aiknowledgebase.service.impl.ConversationStreamSink;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConversationChatStreamSessionTest {

    private final MessageService messageService = mock(MessageService.class);
    private final ConversationStreamSink sink = mock(ConversationStreamSink.class);

    @Test
    void savesBeforeCompletedAndDone() {
        when(messageService.saveExchange(12L, 7L, "question", "answer"))
                .thenReturn(new SavedMessagePair(message(101L), message(102L)));
        ConversationChatStreamSession session = session();
        AgentStreamMetadata metadata = new AgentStreamMetadata("fake-model", "llm", List.of());

        session.onMetadata(metadata);
        session.onToken("ans");
        session.onToken("wer");
        session.onDone();

        InOrder order = inOrder(sink, messageService);
        order.verify(sink).metadata(metadata);
        order.verify(sink).token("ans");
        order.verify(sink).token("wer");
        order.verify(messageService).saveExchange(12L, 7L, "question", "answer");
        order.verify(sink).completed(any());
        order.verify(sink).done();
        order.verify(sink).complete();
        verify(sink, never()).error(any());
    }

    @Test
    void saveFailureProducesErrorWithoutDone() {
        BusinessException failure = new BusinessException(HttpStatus.NOT_FOUND, "对话不存在或无权访问");
        when(messageService.saveExchange(12L, 7L, "question", "answer")).thenThrow(failure);
        ConversationChatStreamSession session = session();
        session.onToken("answer");

        assertThrows(BusinessException.class, session::onDone);
        session.fail(failure);

        verify(sink).error("对话不存在或无权访问");
        verify(sink).complete();
        verify(sink, never()).completed(any());
        verify(sink, never()).done();
    }

    @Test
    void upstreamFailureNeverPersistsOrSendsDone() {
        ConversationChatStreamSession session = session();

        session.fail(new BusinessException(HttpStatus.BAD_GATEWAY, "AI流式请求失败"));

        verify(messageService, never()).saveExchange(any(), any(), any(), any());
        verify(sink).error("AI流式请求失败");
        verify(sink).complete();
        verify(sink, never()).done();
    }

    @Test
    void emptyAssistantAnswerNeverPersistsOrSendsDone() {
        ConversationChatStreamSession session = session();
        session.onToken("   ");

        BusinessException thrown = assertThrows(BusinessException.class, session::onDone);
        session.fail(thrown);

        verify(messageService, never()).saveExchange(any(), any(), any(), any());
        verify(sink).error("AI服务返回空回答");
        verify(sink, never()).done();
    }

    @Test
    void clientSendFailureBeforeDoneNeverPersistsExchange() {
        ConversationChatStreamSession session = session();
        doThrow(new IllegalStateException("client disconnected")).when(sink).token("answer");

        assertThrows(IllegalStateException.class, () -> session.onToken("answer"));

        verify(messageService, never()).saveExchange(any(), any(), any(), any());
        verify(sink, never()).done();
    }

    @Test
    void lifecycleCancellationWinningBeforeDonePreventsLatePersistence() {
        ConversationChatStreamSession session = session();
        session.onToken("answer");

        session.cancel();

        assertThrows(IllegalStateException.class, () -> session.onToken("late"));
        assertThrows(IllegalStateException.class, session::onDone);
        verify(messageService, never()).saveExchange(any(), any(), any(), any());
        verify(sink, never()).completed(any());
        verify(sink, never()).done();
    }

    private ConversationChatStreamSession session() {
        PreparedConversationChat prepared = new PreparedConversationChat(
                12L,
                7L,
                "question",
                new AgentChatRequest(List.of(new AgentMessage("user", "question")), null)
        );
        return new ConversationChatStreamSession(prepared, messageService, sink);
    }

    private Message message(Long id) {
        Message message = new Message();
        message.setId(id);
        return message;
    }
}
