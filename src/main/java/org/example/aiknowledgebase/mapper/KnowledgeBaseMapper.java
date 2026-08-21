package org.example.aiknowledgebase.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.example.aiknowledgebase.entity.KnowledgeBase;

/**
 * 继承BaseMapper<KnowledgeBase>父接口会自带这些方法：
 *   insert(KnowledgeBase)           → 插入一条
 *   deleteById(Long id)             → 按ID逻辑删除（@TableLogic生效，变成更新is_deleted）
 *   updateById(KnowledgeBase)       → 按ID修改
 *   selectById(Long id)             → 按ID查一条
 *   selectList(条件)                 → 按条件查多条
 *   selectPage(分页, 条件)            → 分页查询
 */
@Mapper
public interface KnowledgeBaseMapper extends BaseMapper<KnowledgeBase> {

}
