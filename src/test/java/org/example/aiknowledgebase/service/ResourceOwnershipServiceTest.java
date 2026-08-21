package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.entity.Document;
import org.example.aiknowledgebase.mapper.ConversationMapper;
import org.example.aiknowledgebase.mapper.DocumentMapper;
import org.example.aiknowledgebase.mapper.KnowledgeBaseMapper;
import org.example.aiknowledgebase.mapper.MessageMapper;
import org.example.aiknowledgebase.service.impl.ConversationServiceImpl;
import org.example.aiknowledgebase.service.impl.DocumentServiceImpl;
import org.example.aiknowledgebase.service.impl.KnowledgeBaseServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResourceOwnershipServiceTest {
    @Mock private KnowledgeBaseMapper knowledgeBaseMapper;
    @InjectMocks private KnowledgeBaseServiceImpl knowledgeBaseService;
    @Mock private DocumentMapper documentMapper;
    @Mock private ConversationMapper conversationMapper;
    @Mock private MessageMapper messageMapper;

    @Test
    void knowledgeBaseLookupRejectsMissingOrForeignResource() {
        when(knowledgeBaseMapper.selectOne(any())).thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> knowledgeBaseService.requireOwnedById(10L, 20L)
        );

        assertEquals(404, exception.getStatus().value());
    }

    @Test
    void documentUploadChecksKnowledgeBaseOwnershipBeforeWriting() {
        KnowledgeBaseService kbService = mock(KnowledgeBaseService.class);
        doThrow(new BusinessException(org.springframework.http.HttpStatus.NOT_FOUND, "denied"))
                .when(kbService).requireOwnedById(2L, 1L);
        DocumentServiceImpl service = new DocumentServiceImpl(
                documentMapper, kbService, Path.of("target", "test-uploads").toString(), 1024L);
        MockMultipartFile file = new MockMultipartFile("file", "note.txt", "text/plain", "hello".getBytes());

        assertThrows(BusinessException.class, () -> service.create(file, 2L, 1L));
        verify(documentMapper, never()).insert(any(Document.class));
    }

    @Test
    void documentProcessingRejectsPathNotRegisteredToCurrentUser() {
        KnowledgeBaseService kbService = mock(KnowledgeBaseService.class);
        when(documentMapper.selectOne(any())).thenReturn(null);
        DocumentServiceImpl service = new DocumentServiceImpl(
                documentMapper, kbService, Path.of("target", "test-uploads").toString(), 1024L);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.requireOwnedForProcessing(99L, 2L, 1L)
        );

        assertEquals(404, exception.getStatus().value());
        verify(kbService).requireOwnedById(2L, 1L);
    }

    @Test
    void ordinaryConversationDoesNotRequireKnowledgeBase() {
        KnowledgeBaseService kbService = mock(KnowledgeBaseService.class);
        ConversationServiceImpl service = new ConversationServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(service, "conversationMapper", conversationMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "messageMapper", messageMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "knowledgeBaseService", kbService);
        Conversation conversation = new Conversation();

        service.create(conversation, 1L);

        verifyNoInteractions(kbService);
        verify(conversationMapper).insert(conversation);
        assertEquals(1L, conversation.getUserId());
    }
}
