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
 * 对话会话实体。
 *
 * <p>KNOWLEDGE_POINT：一张 conversation 表表示“一次连续聊天”。</p>
 * <p>
 * 例如用户打开一个新的知识库问答窗口，就创建一条 Conversation；
 * 后续用户问题、AI 回答都写入 message 表，并通过 conversation_id 关联回来。
 * </p>
 */
@Data
@TableName("conversation")
public class Conversation {

    /**
     * 主键 ID。
     *
     * <p>KNOWLEDGE_POINT：IdType.AUTO 表示数据库自增主键。</p>
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 当前对话属于哪个用户。
     *
     * <p>KNOWLEDGE_POINT：用户 ID 不让前端随便传，由 JWT 拦截器解析后在 Controller 中写入。</p>
     */
    private Long userId;

    /**
     * 关联的知识库 ID，可以为空。
     *
     * <p>为空表示普通聊天；不为空表示这个对话主要围绕某个知识库进行 RAG 问答。</p>
     */
    private Long kbId;

    /**
     * 对话标题。
     *
     * <p>可以由前端传入，也可以先用第一条用户消息截断生成，后续再做“AI 自动总结标题”。</p>
     */
    private String title;

    /**
     * 逻辑删除标记。
     *
     * <p>KNOWLEDGE_POINT：@TableLogic 会把 deleteById 转成 UPDATE is_deleted=1，而不是真删数据。</p>
     */
    @TableLogic
    @TableField("is_deleted")
    private Integer isDeleted = 0;

    /**
     * 创建时间：插入时由 TimeMetaObjectHandler 自动填充。
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间：插入和更新时由 TimeMetaObjectHandler 自动填充。
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
