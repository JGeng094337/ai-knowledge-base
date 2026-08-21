package org.example.aiknowledgebase.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.example.aiknowledgebase.entity.Message;

/**
 * 消息 Mapper。
 *
 * <p>KNOWLEDGE_POINT：这里暂时不写 XML SQL，简单查询用 MyBatis-Plus 的 LambdaQueryWrapper 完成。</p>
 */
@Mapper
public interface MessageMapper extends BaseMapper<Message> {
}
