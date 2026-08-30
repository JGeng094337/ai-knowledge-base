package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.client.AiServiceClient;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.AgentChatRequest;
import org.example.aiknowledgebase.dto.AgentMessage;
import org.example.aiknowledgebase.dto.PreparedConversationChat;
import org.example.aiknowledgebase.service.impl.ConversationChatContextService;
import org.example.aiknowledgebase.service.impl.ConversationChatStreamServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConversationChatStreamServiceImplTest {

    @Test
    void rejectedStreamTaskReturnsServiceUnavailableBeforeStartingPythonCall() {
        ConversationChatContextService contextService = mock(ConversationChatContextService.class);
        MessageService messageService = mock(MessageService.class);
        AiServiceClient aiServiceClient = mock(AiServiceClient.class);
        AsyncTaskExecutor executor = mock(AsyncTaskExecutor.class);
        PreparedConversationChat prepared = new PreparedConversationChat(
                12L,
                7L,
                "question",
                new AgentChatRequest(List.of(new AgentMessage("user", "question")), null)
        );
        when(contextService.prepare(12L, 7L, "question")).thenReturn(prepared);
        when(executor.submit(any(Runnable.class))).thenThrow(new TaskRejectedException("full"));
        ConversationChatStreamServiceImpl service = new ConversationChatStreamServiceImpl(
                contextService,
                messageService,
                aiServiceClient,
                executor
        );

        BusinessException thrown = assertThrows(
                BusinessException.class,
                () -> service.stream(12L, 7L, "question")
        );

        assertEquals(503, thrown.getStatus().value());
        assertEquals("AI流式服务繁忙，请稍后重试", thrown.getMessage());
        verify(aiServiceClient, never()).agentChatStream(any(), any());
    }
}
