package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.dto.SavedMessagePair;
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

    /**
     * 查询指定对话最近的消息，并以从旧到新的顺序返回。
     */
    List<Message> listRecent(Long conversationId, int limit);

    /**
     * 在一个MySQL事务中保存本轮user与assistant消息。
     */
    SavedMessagePair saveExchange(
            Long conversationId,
            Long userId,
            String userContent,
            String assistantContent);
}
