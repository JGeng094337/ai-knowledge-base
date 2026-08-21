package org.example.aiknowledgebase.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.example.aiknowledgebase.entity.KnowledgeBase;

public interface KnowledgeBaseService {
    /**
     * 创建知识库，返回创建好的对象
     * @param kb
     * @return
     */
    KnowledgeBase create(KnowledgeBase kb, Long userId);

    /**
     * 根据ID查一条知识库数据
     * @param id
     * @return
     */
    KnowledgeBase getById(Long id, Long userId);

    /**
     * 分页查用户的知识库列表
     * @param userId
     * @param page
     * @param size
     * @return
     */
    Page<KnowledgeBase> listByUserId(Long userId,int page,int size);

    /**
     * 修改知识库
     * @param kb
     * @return
     */
    KnowledgeBase update(KnowledgeBase kb, Long userId);

    /**
     * 删除知识库
     * @param id
     */
    void delete(Long id, Long userId);

    /**
     * 校验知识库是否存在且属于当前用户，如果存在则返回知识库对象，否则抛出异常
     * @param kbId
     * @param userId
     * @return
     */
    KnowledgeBase requireOwnedById(
            Long kbId,
            Long userId
    );
}
