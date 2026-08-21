package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.entity.Message;

import java.util.List;

public interface MessageService {

    /**
     * 往某个对话中追加一条消息。
     */
    Message append(Message message, Long userId);

    /**
     * 查询某个对话下的消息列表。
     */
    List<Message> listByConversationId(Long conversationId, Long userId);
}
