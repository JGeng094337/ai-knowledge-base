package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.client.AiServiceClient;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.AgentChatRequest;
import org.example.aiknowledgebase.dto.AgentChatResponse;
import org.example.aiknowledgebase.dto.SavedMessagePair;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.entity.Message;
import org.example.aiknowledgebase.service.impl.ConversationChatServiceImpl;
import org.example.aiknowledgebase.service.impl.ConversationChatContextService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConversationChatServiceImplTest {

    private final ConversationService conversationService = mock(ConversationService.class);
    private final MessageService messageService = mock(MessageService.class);
    private final AiServiceClient aiServiceClient = mock(AiServiceClient.class);
    private final ConversationChatContextService contextService =
            new ConversationChatContextService(conversationService, messageService);
    private final ConversationChatServiceImpl service =
            new ConversationChatServiceImpl(contextService, messageService, aiServiceClient);

    @Test
    void usesTrustedConversationHistoryThenPersistsSuccessfulPairInOrder() {
        when(conversationService.requireOwnedById(12L, 7L)).thenReturn(conversation(12L, 7L, 5L));
        when(messageService.listRecent(12L, 20)).thenReturn(List.of(
                message(91L, "user", "earlier"),
                message(92L, "assistant", "earlier answer")
        ));
        when(aiServiceClient.agentChat(any())).thenReturn(new AgentChatResponse(
                "answer", "fake-model", "rag", List.of(Map.of("content", "reference")),
                "2026-08-22T00:00:00Z"
        ));
        when(messageService.saveExchange(12L, 7L, "current", "answer")).thenReturn(
                new SavedMessagePair(
                        message(101L, "user", "current"),
                        message(102L, "assistant", "answer")
                )
        );

        var response = service.chat(12L, 7L, "current");

        assertEquals(101L, response.userMessageId());
        assertEquals(102L, response.assistantMessageId());
        assertEquals("answer", response.answer());

        ArgumentCaptor<AgentChatRequest> requestCaptor = ArgumentCaptor.forClass(AgentChatRequest.class);
        InOrder order = inOrder(conversationService, messageService, aiServiceClient);
        order.verify(conversationService).requireOwnedById(12L, 7L);
        order.verify(messageService).listRecent(12L, 20);
        order.verify(aiServiceClient).agentChat(requestCaptor.capture());
        order.verify(messageService).saveExchange(12L, 7L, "current", "answer");

        AgentChatRequest agentRequest = requestCaptor.getValue();
        assertEquals(5L, agentRequest.kbId());
        assertEquals(List.of("earlier", "earlier answer", "current"),
                agentRequest.messages().stream().map(item -> item.content()).toList());
        assertEquals("user", agentRequest.messages().getLast().role());
    }

    @Test
    void pythonFailureDoesNotPersistEitherMessage() {
        when(conversationService.requireOwnedById(12L, 7L)).thenReturn(conversation(12L, 7L, null));
        when(messageService.listRecent(12L, 20)).thenReturn(List.of());
        when(aiServiceClient.agentChat(any())).thenThrow(new RuntimeException("python unavailable"));

        RuntimeException thrown = assertThrows(
                RuntimeException.class,
                () -> service.chat(12L, 7L, "current")
        );

        assertEquals("python unavailable", thrown.getMessage());
        verify(messageService, never()).saveExchange(any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 502, 503, 504})
    void downstreamFailureNeverPersistsMessages(int status) {
        when(conversationService.requireOwnedById(12L, 7L)).thenReturn(conversation(12L, 7L, 5L));
        when(messageService.listRecent(12L, 20)).thenReturn(List.of());
        when(aiServiceClient.agentChat(any())).thenThrow(
                new BusinessException(HttpStatus.valueOf(status), "downstream failed")
        );

        assertThrows(BusinessException.class, () -> service.chat(12L, 7L, "question"));

        verify(messageService, never()).saveExchange(anyLong(), anyLong(), anyString(), anyString());
    }

    @Test
    void emptyAiAnswerNeverPersistsMessages() {
        when(conversationService.requireOwnedById(12L, 7L)).thenReturn(conversation(12L, 7L, null));
        when(messageService.listRecent(12L, 20)).thenReturn(List.of());
        when(aiServiceClient.agentChat(any())).thenReturn(new AgentChatResponse(
                "   ", "fake-model", "llm", List.of(), "2026-08-22T00:00:00Z"
        ));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.chat(12L, 7L, "question")
        );

        assertEquals(502, exception.getStatus().value());
        verify(messageService, never()).saveExchange(anyLong(), anyLong(), anyString(), anyString());
    }

    private Conversation conversation(Long id, Long userId, Long kbId) {
        Conversation conversation = new Conversation();
        conversation.setId(id);
        conversation.setUserId(userId);
        conversation.setKbId(kbId);
        return conversation;
    }

    private Message message(Long id, String role, String content) {
        Message message = new Message();
        message.setId(id);
        message.setConversationId(12L);
        message.setRole(role);
        message.setContent(content);
        return message;
    }
}
