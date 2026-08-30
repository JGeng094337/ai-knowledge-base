package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.dto.AgentMessage;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.entity.Message;
import org.example.aiknowledgebase.service.impl.ConversationChatContextService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConversationChatContextServiceTest {

    private final ConversationService conversationService = mock(ConversationService.class);
    private final MessageService messageService = mock(MessageService.class);
    private final ConversationChatContextService service =
            new ConversationChatContextService(conversationService, messageService);

    @Test
    void preparesTrustedHistoryKbAndCurrentQuestion() {
        Conversation conversation = new Conversation();
        conversation.setId(12L);
        conversation.setUserId(7L);
        conversation.setKbId(4L);

        Message user = message("user", "earlier question");
        Message assistant = message("assistant", "earlier answer");
        when(conversationService.requireOwnedById(12L, 7L)).thenReturn(conversation);
        when(messageService.listRecent(12L, 20)).thenReturn(List.of(user, assistant));

        var prepared = service.prepare(12L, 7L, "current question");

        assertEquals(12L, prepared.conversationId());
        assertEquals(7L, prepared.userId());
        assertEquals("current question", prepared.currentMessage());
        assertEquals(4L, prepared.agentRequest().kbId());
        assertEquals(List.of(
                new AgentMessage("user", "earlier question"),
                new AgentMessage("assistant", "earlier answer"),
                new AgentMessage("user", "current question")
        ), prepared.agentRequest().messages());
        verify(conversationService).requireOwnedById(12L, 7L);
        verify(messageService).listRecent(12L, 20);
    }

    private Message message(String role, String content) {
        Message message = new Message();
        message.setRole(role);
        message.setContent(content);
        return message;
    }
}
