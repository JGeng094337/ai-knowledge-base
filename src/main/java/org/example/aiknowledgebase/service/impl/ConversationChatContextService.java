package org.example.aiknowledgebase.service.impl;

import org.example.aiknowledgebase.dto.AgentChatRequest;
import org.example.aiknowledgebase.dto.AgentMessage;
import org.example.aiknowledgebase.dto.PreparedConversationChat;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.service.ConversationService;
import org.example.aiknowledgebase.service.MessageService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/** 为同步和流式聊天准备同一份可信Conversation上下文。 */
@Service
public class ConversationChatContextService {

    private static final int HISTORY_LIMIT = 20;

    private final ConversationService conversationService;
    private final MessageService messageService;

    public ConversationChatContextService(
            ConversationService conversationService,
            MessageService messageService
    ) {
        this.conversationService = conversationService;
        this.messageService = messageService;
    }

    public PreparedConversationChat prepare(Long conversationId, Long userId, String currentMessage) {
        Conversation conversation = conversationService.requireOwnedById(conversationId, userId);
        List<AgentMessage> messages = messageService.listRecent(conversationId, HISTORY_LIMIT).stream()
                .map(item -> new AgentMessage(item.getRole(), item.getContent()))
                .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
        messages.add(new AgentMessage("user", currentMessage));
        return new PreparedConversationChat(
                conversationId,
                userId,
                currentMessage,
                new AgentChatRequest(List.copyOf(messages), conversation.getKbId())
        );
    }
}
