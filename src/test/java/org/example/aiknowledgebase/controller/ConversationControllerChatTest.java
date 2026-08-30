package org.example.aiknowledgebase.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.example.aiknowledgebase.dto.ConversationChatRequest;
import org.example.aiknowledgebase.dto.ConversationChatResponse;
import org.example.aiknowledgebase.service.ConversationChatService;
import org.example.aiknowledgebase.service.ConversationChatStreamService;
import org.example.aiknowledgebase.service.ConversationService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConversationControllerChatTest {

    private final ConversationService conversationService = mock(ConversationService.class);
    private final ConversationChatService conversationChatService = mock(ConversationChatService.class);
    private final ConversationChatStreamService conversationChatStreamService = mock(ConversationChatStreamService.class);
    private final ConversationController controller =
            new ConversationController(conversationService, conversationChatService, conversationChatStreamService);

    @Test
    void chatUsesPathConversationAndJwtUserInsteadOfClientSuppliedIdentity() {
        ConversationChatResponse expected = new ConversationChatResponse(
                12L,
                101L,
                102L,
                "回答",
                "test-model",
                "llm",
                List.of(),
                "2026-08-22T00:00:00Z"
        );
        when(conversationChatService.chat(12L, 7L, "继续解释"))
                .thenReturn(expected);

        var result = controller.chat(
                12L,
                new ConversationChatRequest("继续解释"),
                requestFor(7L)
        );

        assertSame(expected, result.getData());
        verify(conversationChatService).chat(12L, 7L, "继续解释");
    }

    @Test
    void streamUsesSamePathConversationJwtUserAndMessage() {
        SseEmitter expected = new SseEmitter();
        when(conversationChatStreamService.stream(12L, 7L, "继续解释")).thenReturn(expected);

        SseEmitter result = controller.chatStream(
                12L,
                new ConversationChatRequest("继续解释"),
                requestFor(7L)
        );

        assertSame(expected, result);
        verify(conversationChatStreamService).stream(12L, 7L, "继续解释");
    }

    private HttpServletRequest requestFor(Long userId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("userId", userId);
        return request;
    }
}
