package org.example.aiknowledgebase.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.example.aiknowledgebase.entity.Document;
import org.springframework.web.multipart.MultipartFile;

public interface DocumentService {
    /**
     * 上传文件
     * @param file
     * @param kbId
     * @param userId
     * @return
     */
    Document create(MultipartFile file,Long kbId,Long userId);

    /**
     * 查询列
     * @param kbId
     * @param page
     * @param size
     * @return
     */
    Page<Document> listByKbId(Long kbId, Long userId, int page, int size);

    Document requireOwnedForProcessing(Long documentId, Long kbId, Long userId);

    Document claimForProcessing(Long documentId, Long kbId, Long userId);

    void completeProcessing(Long documentId, int chunkCount);

    void failProcessing(Long documentId);

    Document claimForDeletion(Long documentId, Long userId);

    void deletePhysicalFile(Document document);

    void completeDeletion(Long documentId);

    void failDeletion(Long documentId);
}
