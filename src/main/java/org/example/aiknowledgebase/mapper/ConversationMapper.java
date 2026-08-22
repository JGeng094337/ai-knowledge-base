package org.example.aiknowledgebase.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.aiknowledgebase.entity.Conversation;

/**
 * 对话 Mapper。
 *
 * <p>KNOWLEDGE_POINT：BaseMapper 已经提供 insert、selectById、selectPage、updateById、deleteById 等基础 CRUD。</p>
 */
@Mapper
public interface ConversationMapper extends BaseMapper<Conversation> {

    @Select("""
            SELECT id, user_id, kb_id, title, is_deleted, create_time, update_time
            FROM conversation
            WHERE id = #{conversationId}
              AND user_id = #{userId}
              AND is_deleted = 0
            FOR UPDATE
            """)
    Conversation selectOwnedActiveForUpdate(
            @Param("conversationId") Long conversationId,
            @Param("userId") Long userId);
}
