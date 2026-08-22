package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.mapper.ConversationMapper;
import org.example.aiknowledgebase.mapper.MessageMapper;
import org.example.aiknowledgebase.service.impl.ConversationServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversationServiceImplTest {

    @Mock private ConversationMapper conversationMapper;
    @Mock private MessageMapper messageMapper;
    @Mock private KnowledgeBaseService knowledgeBaseService;
    @InjectMocks private ConversationServiceImpl service;

    @Test
    void requireOwnedByIdReturnsConversationMatchedByConversationAndUser() {
        Conversation expected = new Conversation();
        expected.setId(12L);
        expected.setUserId(7L);
        when(conversationMapper.selectOne(any())).thenReturn(expected);

        Conversation actual = service.requireOwnedById(12L, 7L);

        assertSame(expected, actual);
    }

    @Test
    void requireOwnedByIdHidesWhetherConversationIsMissingOrForeign() {
        when(conversationMapper.selectOne(any())).thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.requireOwnedById(12L, 7L)
        );

        assertEquals(404, exception.getStatus().value());
        assertEquals("对话不存在或无权访问", exception.getMessage());
    }
}
