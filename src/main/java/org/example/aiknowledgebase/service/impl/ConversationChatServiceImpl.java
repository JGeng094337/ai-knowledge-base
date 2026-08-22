package org.example.aiknowledgebase.service.impl;

import org.example.aiknowledgebase.client.AiServiceClient;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.AgentChatRequest;
import org.example.aiknowledgebase.dto.AgentChatResponse;
import org.example.aiknowledgebase.dto.AgentMessage;
import org.example.aiknowledgebase.dto.ConversationChatResponse;
import org.example.aiknowledgebase.dto.SavedMessagePair;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.service.ConversationChatService;
import org.example.aiknowledgebase.service.ConversationService;
import org.example.aiknowledgebase.service.MessageService;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/** 编排一轮 Conversation 内的非流式 AI 问答。 */
@Service
public class ConversationChatServiceImpl implements ConversationChatService {

    private static final int HISTORY_LIMIT = 20;

    private final ConversationService conversationService;
    private final MessageService messageService;
    private final AiServiceClient aiServiceClient;

    public ConversationChatServiceImpl(
            ConversationService conversationService,
            MessageService messageService,
            AiServiceClient aiServiceClient
    ) {
        this.conversationService = conversationService;
        this.messageService = messageService;
        this.aiServiceClient = aiServiceClient;
    }

    @Override
    public ConversationChatResponse chat(Long conversationId, Long userId, String message) {
        Conversation conversation = conversationService.requireOwnedById(conversationId, userId);

        List<AgentMessage> messages = messageService.listRecent(conversationId, HISTORY_LIMIT).stream()
                .map(item -> new AgentMessage(item.getRole(), item.getContent()))
                .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
        messages.add(new AgentMessage("user", message));

        AgentChatResponse ai = aiServiceClient.agentChat(
                new AgentChatRequest(messages, conversation.getKbId())
        );
        if (!StringUtils.hasText(ai.answer())) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "AI服务返回空回答");
        }
        SavedMessagePair saved = messageService.saveExchange(
                conversationId, userId, message, ai.answer());

        return new ConversationChatResponse(
                conversationId,
                saved.userMessage().getId(),
                saved.assistantMessage().getId(),
                ai.answer(),
                ai.model(),
                ai.source(),
                ai.references(),
                ai.timestamp()
        );
    }
}
