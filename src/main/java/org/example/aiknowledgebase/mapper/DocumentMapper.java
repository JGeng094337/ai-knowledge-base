package org.example.aiknowledgebase.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.example.aiknowledgebase.entity.Document;

@Mapper
public interface DocumentMapper extends BaseMapper<Document> {
}
