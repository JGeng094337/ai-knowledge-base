package org.example.aiknowledgebase.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对话消息实体。
 *
 * <p>KNOWLEDGE_POINT：conversation 是“聊天窗口”，message 是窗口中的每一条消息。</p>
 * <p>
 * 一条用户问题 role=user，一条 AI 回答 role=assistant。
 * 这样持久化后，后续可以恢复历史上下文，也可以在页面展示完整聊天记录。
 * </p>
 */
@Data
@TableName("message")
public class Message {

    /**
     * 主键 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属对话 ID。
     *
     * <p>KNOWLEDGE_POINT：通过 conversation_id 把多条 message 归到同一个 conversation 下。</p>
     */
    private Long conversationId;

    /**
     * 消息角色。
     *
     * <p>当前只允许 user / assistant，分别代表用户消息和 AI 回复。</p>
     */
    private String role;

    /**
     * 消息正文。
     */
    private String content;

    /**
     * 逻辑删除标记。
     */
    @TableLogic
    @TableField("is_deleted")
    private Integer isDeleted;

    /**
     * 创建时间：插入时自动填充。
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
