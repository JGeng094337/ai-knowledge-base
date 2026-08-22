package org.example.aiknowledgebase.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.SavedMessagePair;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.entity.Message;
import org.example.aiknowledgebase.mapper.ConversationMapper;
import org.example.aiknowledgebase.mapper.MessageMapper;
import org.example.aiknowledgebase.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.Set;

@Service
public class MessageServiceImpl implements MessageService {

    private static final Set<String> CLIENT_ALLOWED_ROLES = Set.of("user");

    @Autowired
    private MessageMapper messageMapper;

    @Autowired
    private ConversationMapper conversationMapper;

    @Override
    public Message append(Message message, Long userId) {
        validateMessage(message);
        ensureConversationBelongsToUser(message.getConversationId(), userId);

        messageMapper.insert(message);
        return message;
    }

    @Override
    public List<Message> listByConversationId(Long conversationId, Long userId) {
        ensureConversationBelongsToUser(conversationId, userId);

        LambdaQueryWrapper<Message> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Message::getConversationId, conversationId)
                .orderByAsc(Message::getCreateTime)
                .orderByAsc(Message::getId);
        return messageMapper.selectList(wrapper);
    }

    @Override
    public List<Message> listRecent(Long conversationId, int limit) {
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("limit必须在1到100之间");
        }

        LambdaQueryWrapper<Message> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Message::getConversationId, conversationId)
                .orderByDesc(Message::getCreateTime)
                .orderByDesc(Message::getId)
                .last("LIMIT " + limit);
        List<Message> newestFirst = messageMapper.selectList(wrapper);
        Collections.reverse(newestFirst);
        return newestFirst;
    }

    @Override
    @Transactional
    public SavedMessagePair saveExchange(
            Long conversationId,
            Long userId,
            String userContent,
            String assistantContent) {
        if (conversationMapper.selectOwnedActiveForUpdate(conversationId, userId) == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "对话不存在或无权访问");
        }
        if (!StringUtils.hasText(assistantContent)) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "AI服务返回空回答");
        }
        Message userMessage = message(conversationId, "user", userContent);
        messageMapper.insert(userMessage);

        Message assistantMessage = message(conversationId, "assistant", assistantContent);
        messageMapper.insert(assistantMessage);
        return new SavedMessagePair(userMessage, assistantMessage);
    }

    /**
     * 校验消息基本字段。
     *
     * <p>KNOWLEDGE_POINT：Controller 负责接收请求，Service 负责业务规则。</p>
     */
    private void validateMessage(Message message) {
        if (message.getConversationId() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "conversationId不能为空");
        }
        if (!StringUtils.hasText(message.getRole()) || !CLIENT_ALLOWED_ROLES.contains(message.getRole())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "客户端只能追加user消息");
        }
        if (!StringUtils.hasText(message.getContent())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "content不能为空");
        }
    }

    /**
     * 校验当前登录用户是否拥有这个对话。
     */
    private void ensureConversationBelongsToUser(Long conversationId, Long userId) {
        LambdaQueryWrapper<Conversation> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Conversation::getId, conversationId)
                .eq(Conversation::getUserId, userId);

        if (conversationMapper.selectCount(wrapper) == 0) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "对话不存在或无权访问");
        }
    }

    private Message message(Long conversationId, String role, String content) {
        Message message = new Message();
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setContent(content);
        return message;
    }
}
