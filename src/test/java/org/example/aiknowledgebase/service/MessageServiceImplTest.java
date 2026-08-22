package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.SavedMessagePair;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.entity.Message;
import org.example.aiknowledgebase.mapper.ConversationMapper;
import org.example.aiknowledgebase.mapper.MessageMapper;
import org.example.aiknowledgebase.service.impl.MessageServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageServiceImplTest {

    @Mock private MessageMapper messageMapper;
    @Mock private ConversationMapper conversationMapper;
    @InjectMocks private MessageServiceImpl service;

    @Test
    void listRecentReturnsLatestRowsInChronologicalOrder() {
        Message older = message(1L, "user", "first");
        Message newer = message(2L, "assistant", "second");
        when(messageMapper.selectList(any()))
                .thenReturn(new ArrayList<>(List.of(newer, older)));

        List<Message> actual = service.listRecent(12L, 20);

        assertEquals(List.of(older, newer), actual);
        verify(messageMapper).selectList(any());
    }

    @Test
    void saveExchangeReturnsBothInsertedMessagesFromOneTransactionalMethod() throws Exception {
        when(conversationMapper.selectOwnedActiveForUpdate(12L, 7L))
                .thenReturn(new Conversation());
        doAnswer(invocation -> {
            Message value = invocation.getArgument(0);
            value.setId("user".equals(value.getRole()) ? 101L : 102L);
            return 1;
        }).when(messageMapper).insert(any(Message.class));

        SavedMessagePair pair = service.saveExchange(12L, 7L, "question", "answer");

        assertEquals(101L, pair.userMessage().getId());
        assertEquals("user", pair.userMessage().getRole());
        assertEquals(102L, pair.assistantMessage().getId());
        assertEquals("assistant", pair.assistantMessage().getRole());
        Method method = MessageServiceImpl.class.getMethod(
                "saveExchange", Long.class, Long.class, String.class, String.class);
        assertNotNull(method.getAnnotation(Transactional.class));
    }

    @Test
    void assistantInsertFailurePropagatesFromTransactionalPairSave() {
        when(conversationMapper.selectOwnedActiveForUpdate(12L, 7L))
                .thenReturn(new Conversation());
        doAnswer(invocation -> {
            Message value = invocation.getArgument(0);
            if ("user".equals(value.getRole())) {
                value.setId(101L);
                return 1;
            }
            throw new RuntimeException("assistant insert failed");
        }).when(messageMapper).insert(any(Message.class));

        RuntimeException thrown = assertThrows(
                RuntimeException.class,
                () -> service.saveExchange(12L, 7L, "question", "answer")
        );

        assertEquals("assistant insert failed", thrown.getMessage());
    }

    @Test
    void deletedConversationAfterAiCallPreventsBothInserts() {
        when(conversationMapper.selectOwnedActiveForUpdate(12L, 7L)).thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.saveExchange(12L, 7L, "question", "answer")
        );

        assertEquals(404, exception.getStatus().value());
        verify(messageMapper, never()).insert(any(Message.class));
    }

    @Test
    void publicAppendRejectsAssistantContentBeforeInsert() {
        Message assistant = message(null, "assistant", "forged answer");
        assistant.setConversationId(12L);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.append(assistant, 7L)
        );

        assertEquals(400, exception.getStatus().value());
        verify(messageMapper, never()).insert(any(Message.class));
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
