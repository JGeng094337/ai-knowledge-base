package org.example.aiknowledgebase.service.impl;

import org.example.aiknowledgebase.client.AiServiceClient;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.AgentChatRequest;
import org.example.aiknowledgebase.dto.AgentChatResponse;
import org.example.aiknowledgebase.dto.ConversationChatResponse;
import org.example.aiknowledgebase.dto.PreparedConversationChat;
import org.example.aiknowledgebase.dto.SavedMessagePair;
import org.example.aiknowledgebase.service.ConversationChatService;
import org.example.aiknowledgebase.service.MessageService;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

/** 编排一轮 Conversation 内的非流式 AI 问答。 */
@Service
public class ConversationChatServiceImpl implements ConversationChatService {

    private final ConversationChatContextService contextService;
    private final MessageService messageService;
    private final AiServiceClient aiServiceClient;

    public ConversationChatServiceImpl(
            ConversationChatContextService contextService,
            MessageService messageService,
            AiServiceClient aiServiceClient
    ) {
        this.contextService = contextService;
        this.messageService = messageService;
        this.aiServiceClient = aiServiceClient;
    }

    @Override
    public ConversationChatResponse chat(Long conversationId, Long userId, String message) {
        PreparedConversationChat prepared = contextService.prepare(conversationId, userId, message);
        AgentChatResponse ai = aiServiceClient.agentChat(prepared.agentRequest());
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
