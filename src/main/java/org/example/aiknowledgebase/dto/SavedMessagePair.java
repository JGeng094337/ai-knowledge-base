package org.example.aiknowledgebase.dto;

import org.example.aiknowledgebase.entity.Message;

/**
 * 一轮成功问答在MySQL中成对写入的两条消息。
 */
public record SavedMessagePair(
        Message userMessage,
        Message assistantMessage
) {
}
