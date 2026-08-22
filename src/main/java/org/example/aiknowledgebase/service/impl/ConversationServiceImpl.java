package org.example.aiknowledgebase.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.ConversationDetailResponse;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.entity.Message;
import org.example.aiknowledgebase.mapper.ConversationMapper;
import org.example.aiknowledgebase.mapper.MessageMapper;
import org.example.aiknowledgebase.service.ConversationService;
import org.example.aiknowledgebase.service.KnowledgeBaseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class ConversationServiceImpl implements ConversationService {

    @Autowired
    private ConversationMapper conversationMapper;

    @Autowired
    private KnowledgeBaseService knowledgeBaseService;

    @Autowired
    private MessageMapper messageMapper;

    @Override
    public Conversation create(Conversation conversation, Long userId) {
        // KNOWLEDGE_POINT：userId 必须以后端解析的 JWT 为准，不能相信前端传来的 userId。
        if (conversation.getKbId() != null) {
            knowledgeBaseService.requireOwnedById(conversation.getKbId(), userId);
        }

        conversation.setUserId(userId);

        // KNOWLEDGE_POINT：给标题一个兜底值，避免数据库中出现空标题，页面列表也更容易展示。
        if (!StringUtils.hasText(conversation.getTitle())) {
            conversation.setTitle("新对话");
        }

        conversationMapper.insert(conversation);
        return conversation;
    }

    @Override
    public Page<Conversation> listByUserId(Long userId, int page, int size) {
        validatePage(page, size);
        Page<Conversation> pageParam = new Page<>(page, size);
        LambdaQueryWrapper<Conversation> wrapper = new LambdaQueryWrapper<>();

        // KNOWLEDGE_POINT：只查询当前登录用户自己的对话，避免 A 用户看到 B 用户的历史记录。
        wrapper.eq(Conversation::getUserId, userId)
                .orderByDesc(Conversation::getUpdateTime);

        return conversationMapper.selectPage(pageParam, wrapper);
    }

    @Override
    public ConversationDetailResponse getDetail(Long id, Long userId) {
        Conversation conversation = requireOwnedById(id, userId);

        LambdaQueryWrapper<Message> messageWrapper = new LambdaQueryWrapper<>();
        messageWrapper.eq(Message::getConversationId, id)
                .orderByAsc(Message::getCreateTime)
                .orderByAsc(Message::getId);
        List<Message> messages = messageMapper.selectList(messageWrapper);

        ConversationDetailResponse response = new ConversationDetailResponse();
        response.setConversation(conversation);
        response.setMessages(messages);
        return response;
    }

    @Override
    @Transactional
    public void delete(Long id, Long userId) {
        // 与AI回答落库使用同一行锁，避免删除与消息成对写入交叉执行。
        if (conversationMapper.selectOwnedActiveForUpdate(id, userId) == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "对话不存在或无权访问");
        }
        LambdaQueryWrapper<Message> messageWrapper = new LambdaQueryWrapper<>();
        messageWrapper.eq(Message::getConversationId, id);
        messageMapper.delete(messageWrapper);
        conversationMapper.deleteById(id);
    }

    /**
     * 查询“属于当前用户”的对话。
     *
     * <p>KNOWLEDGE_POINT：这是权限校验的核心复用方法。</p>
     * <p>
     * 如果只写 selectById(id)，就只能证明对话存在，不能证明它属于当前用户。
     * 所以这里同时加 id 和 userId 两个条件。
     * </p>
     */
    @Override
    public Conversation requireOwnedById(Long id, Long userId) {
        LambdaQueryWrapper<Conversation> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Conversation::getId, id)
                .eq(Conversation::getUserId, userId);

        Conversation conversation = conversationMapper.selectOne(wrapper);
        if (conversation == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "对话不存在或无权访问");
        }
        return conversation;
    }

    private void validatePage(int page, int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "page必须大于0，size必须在1到100之间");
        }
    }
}
