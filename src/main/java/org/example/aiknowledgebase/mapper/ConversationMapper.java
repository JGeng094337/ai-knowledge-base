package org.example.aiknowledgebase.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.example.aiknowledgebase.entity.Conversation;

/**
 * 对话 Mapper。
 *
 * <p>KNOWLEDGE_POINT：BaseMapper 已经提供 insert、selectById、selectPage、updateById、deleteById 等基础 CRUD。</p>
 */
@Mapper
public interface ConversationMapper extends BaseMapper<Conversation> {
}
