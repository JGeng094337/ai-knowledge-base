package org.example.aiknowledgebase.dto;

import lombok.Data;
import org.example.aiknowledgebase.entity.Conversation;
import org.example.aiknowledgebase.entity.Message;

import java.util.List;

/**
 * 对话详情响应 DTO。
 *
 * <p>KNOWLEDGE_POINT：DTO 用来组织接口返回结构，不一定和数据库表一一对应。</p>
 * <p>
 * 这里详情接口需要同时返回 conversation 本身和它下面的 messages，
 * 所以单独建一个响应对象，比直接返回 Map 更清晰。
 * </p>
 */
@Data
public class ConversationDetailResponse {
    private Conversation conversation;
    private List<Message> messages;
}
