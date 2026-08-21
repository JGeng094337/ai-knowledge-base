package org.example.aiknowledgebase.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.entity.KnowledgeBase;
import org.example.aiknowledgebase.mapper.KnowledgeBaseMapper;
import org.example.aiknowledgebase.service.KnowledgeBaseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;

@Service
public class KnowledgeBaseServiceImpl implements KnowledgeBaseService {
    @Autowired
    private KnowledgeBaseMapper kbMapper;

    @Override
    public KnowledgeBase create(KnowledgeBase kb, Long userId) {
        kb.setUserId(userId);
        kbMapper.insert(kb);        //BaseMapper自带方法，执行insert插入语句
        return kb;      //Insert生成数据库数据后将生成的自增主键id自动回填到kb对象里
    }

    @Override
    public KnowledgeBase getById(Long id, Long userId) {
        return requireOwnedById(id, userId);
    }

    @Override
    public Page<KnowledgeBase> listByUserId(Long userId, int page, int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "page必须大于0，size必须在1到100之间");
        }
        //创建分页对象，第page页，每页size条     Page<KnowledgeBase>:Mybatis-plus分页对象，封装分页餐数和结果
        Page<KnowledgeBase> pageParam = new Page<>(page,size);
        /**
         * 核心组件：
         * LambdaQueryWrapper：类型安全的查询条件构造器
         * 用LambdaQueryWrapper写条件：WHERE is_delete = 0 AND user_id = ? ORDER BY create_time DESC
         * Lambda写法：方法和变量名绑定，不容易写错字段名
         * 查询条件：
         * eq(KnowledgeBase::getUserId, userId): WHERE user_id = ?
         * 自动添加 is_delete = 0（由 @TableLogic 注解控制）
         * orderByDesc(KnowledgeBase::getCreateTime): ORDER BY create_time DESC（按创建时间倒序）
         * 返回值：包含总记录数、当前页数据、分页信息的 Page 对象
         * */
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<KnowledgeBase> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
        wrapper.eq(KnowledgeBase::getUserId,userId).orderByDesc(KnowledgeBase::getCreateTime);
        return kbMapper.selectPage(pageParam,wrapper);
    }

    @Override
    public KnowledgeBase update(KnowledgeBase kb, Long userId) {
        requireOwnedById(kb.getId(), userId);
        kb.setUserId(null);
        kbMapper.updateById(kb);
        return requireOwnedById(kb.getId(), userId);
    }

    /**
     * 逻辑删除指定的知识库记录
     * 关键机制：由于实体类中有 @TableLogic 注解，不会真正 DELETE 记录
     * 实际执行：UPDATE knowledge_base SET is_delete = 1 WHERE id = ?
     * 好处：
     * 保留历史数据，可追溯
     * 可恢复误删数据
     * 符合审计要求
     */
    @Override
    public void delete(Long id, Long userId) {
        requireOwnedById(id, userId);
        kbMapper.deleteById(id);        //TableLogic生效，UPDATE SET is_delete = 1  不是真删除（软删除）
    }

    @Override
    public KnowledgeBase requireOwnedById(Long kbId, Long userId) {
        if (kbId == null || userId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "知识库ID或用户ID不能为空");
        }
        LambdaQueryWrapper<KnowledgeBase> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(KnowledgeBase::getId, kbId)
                .eq(KnowledgeBase::getUserId, userId);
        KnowledgeBase kb = kbMapper.selectOne(wrapper);
        if (kb == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "知识库不存在或无权限访问");
        }
        return kb;
    }
}
