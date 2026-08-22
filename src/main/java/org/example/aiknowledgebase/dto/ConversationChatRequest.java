package org.example.aiknowledgebase.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 对话内AI问答的公开请求。
 *
 * 客户端只提交当前问题；用户、知识库、历史和消息角色均由服务端可信数据决定。
 */
public record ConversationChatRequest(
        @NotBlank(message = "message不能为空")
        @Size(max = 4000, message = "message长度不能超过4000")
        String message
) {
}
