package org.example.aiknowledgebase.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.example.aiknowledgebase.client.AiServiceClient;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.AiChatRequest;
import org.example.aiknowledgebase.dto.DocumentProcessRequest;
import org.example.aiknowledgebase.entity.Document;
import org.example.aiknowledgebase.service.DocumentService;
import org.example.aiknowledgebase.service.KnowledgeBaseService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiControllerAuthorizationTest {
    private final AiServiceClient client = mock(AiServiceClient.class);
    private final KnowledgeBaseService kbService = mock(KnowledgeBaseService.class);
    private final DocumentService documentService = mock(DocumentService.class);
    private final AiController controller = new AiController(client, kbService, documentService);

    @Test
    void chatWithKnowledgeBaseChecksCurrentUserOwnershipBeforeForwarding() {
        AiChatRequest body = new AiChatRequest("question", 9);

        controller.chat(body, requestFor(7L));

        verify(kbService).requireOwnedById(9L, 7L);
        verify(client).chat(body);
    }

    @Test
    void ragWithoutKnowledgeBaseIsRejected() {
        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> controller.chatRag(new AiChatRequest("question", null), requestFor(7L))
        );

        assertEquals(400, exception.getStatus().value());
        verifyNoInteractions(client);
    }

    @Test
    void documentProcessingForwardsOnlyDatabaseTrustedPath() {
        Document stored = new Document();
        stored.setId(15L);
        stored.setFilePath("D:\\trusted\\stored.pdf");
        stored.setOriginalName("stored.pdf");
        when(documentService.requireOwnedForProcessing(15L, 9L, 7L))
                .thenReturn(stored);

        controller.processDocument(
                new DocumentProcessRequest(15L, 9), requestFor(7L));

        verify(client).processDocument("D:\\trusted\\stored.pdf", 9, 15L, "stored.pdf");
    }

    private HttpServletRequest requestFor(Long userId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("userId", userId);
        return request;
    }
}
