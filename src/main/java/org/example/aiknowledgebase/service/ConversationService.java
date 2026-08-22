package org.example.aiknowledgebase.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.example.aiknowledgebase.dto.ConversationDetailResponse;
import org.example.aiknowledgebase.entity.Conversation;

public interface ConversationService {

    /**
     * 创建对话。
     *
     * @param conversation 前端传入的标题、kbId 等信息
     * @param userId 当前登录用户 ID，由 JWT 拦截器解析得到
     * @return 创建后的对话
     */
    Conversation create(Conversation conversation, Long userId);

    /**
     * 分页查询当前用户自己的对话列表。
     */
    Page<Conversation> listByUserId(Long userId, int page, int size);

    /**
     * 查询对话详情，包含消息列表。
     */
    ConversationDetailResponse getDetail(Long id, Long userId);

    /**
     * 查询属于当前登录用户的对话，不存在或无权访问时统一返回404。
     */
    Conversation requireOwnedById(Long id, Long userId);

    /**
     * 删除当前用户自己的对话。
     */
    void delete(Long id, Long userId);
}
