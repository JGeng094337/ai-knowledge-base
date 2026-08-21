package org.example.aiknowledgebase.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.entity.Document;
import org.example.aiknowledgebase.entity.DocumentStatus;
import org.example.aiknowledgebase.mapper.DocumentMapper;
import org.example.aiknowledgebase.service.DocumentService;
import org.example.aiknowledgebase.service.KnowledgeBaseService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@Slf4j
public class DocumentServiceImpl implements DocumentService {
    private static final Set<String> ALLOWED_SUFFIXES = Set.of(".txt", ".md", ".markdown", ".pdf");

    private final DocumentMapper documentMapper;
    private final KnowledgeBaseService knowledgeBaseService;
    private final Path uploadDir;
    private final long maxUploadBytes;

    public DocumentServiceImpl(DocumentMapper documentMapper,
                               KnowledgeBaseService knowledgeBaseService,
                               @Value("${app.upload-dir:${user.dir}/uploads}") String uploadDir,
                               @Value("${app.upload.max-bytes:20971520}") long maxUploadBytes) {
        this.documentMapper = documentMapper;
        this.knowledgeBaseService = knowledgeBaseService;
        this.uploadDir = Paths.get(uploadDir).toAbsolutePath().normalize();     //把路径字符串转换成Path对象，并且猪按换成绝对路径，再删掉冗余部分
        this.maxUploadBytes = maxUploadBytes;
    }

    @Override
    public Document create(MultipartFile file, Long kbId, Long userId) {
        knowledgeBaseService.requireOwnedById(kbId, userId);
        String originalName = validateAndNormalizeName(file);
        String suffix = originalName.substring(originalName.lastIndexOf('.')).toLowerCase(Locale.ROOT);

        try {
            Files.createDirectories(uploadDir);
        } catch (IOException e) {
            throw new BusinessException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "无法创建文件存储目录",
                    e
            );
        }

        Path target = uploadDir.resolve(UUID.randomUUID() + suffix).normalize();
        if (!target.startsWith(uploadDir)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "非法文件路径");
        }

        try {
            file.transferTo(target);
            Document doc = new Document();
            doc.setKbId(kbId);
            doc.setUserId(userId);
            doc.setOriginalName(originalName);
            doc.setFilePath(target.toString());
            doc.setFileSize(file.getSize());
            doc.setFileType(suffix);
            doc.setStatus(DocumentStatus.PENDING.value());
            documentMapper.insert(doc);
            return doc;
        } catch (Exception e) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException cleanupFailure) {
                log.error("上传补偿删除失败，目标路径={}", target, cleanupFailure);
            }
            if (e instanceof BusinessException businessException) {
                throw businessException;
            }
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "文件上传失败", e);
        }
    }

    @Override
    public Page<Document> listByKbId(Long kbId, Long userId, int page, int size) {
        knowledgeBaseService.requireOwnedById(kbId, userId);
        validatePage(page, size);
        Page<Document> pageParam = new Page<>(page, size);
        LambdaQueryWrapper<Document> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Document::getKbId, kbId)
                .eq(Document::getUserId, userId)
                .orderByDesc(Document::getCreateTime);
        return documentMapper.selectPage(pageParam, wrapper);
    }

    @Override
    public Document requireOwnedForProcessing(Long documentId, Long kbId, Long userId) {
        if (documentId == null || kbId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "documentId和kbId不能为空");
        }
        knowledgeBaseService.requireOwnedById(kbId, userId);
        LambdaQueryWrapper<Document> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Document::getId, documentId)
                .eq(Document::getKbId, kbId)
                .eq(Document::getUserId, userId);
        Document document = documentMapper.selectOne(wrapper);
        if (document == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "文档不存在或无权限处理");
        }
        return document;
    }

    @Override
    public Document claimForProcessing(Long documentId, Long kbId, Long userId) {
        Document document = requireOwnedForProcessing(documentId, kbId, userId);
        LambdaUpdateWrapper<Document> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(Document::getId, documentId)
                .eq(Document::getUserId, userId)
                .eq(Document::getIsDeleted, 0)
                .and(status -> status
                        .in(Document::getStatus,
                                DocumentStatus.PENDING.value(),
                                DocumentStatus.COMPLETED.value(),
                                DocumentStatus.FAILED.value())
                        .or()
                        .isNull(Document::getStatus))
                .set(Document::getStatus, DocumentStatus.PROCESSING.value());
        if (documentMapper.update(null, wrapper) != 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "文档正在处理或当前状态不允许处理");
        }
        document.setStatus(DocumentStatus.PROCESSING.value());
        return document;
    }

    @Override
    public void completeProcessing(Long documentId, int chunkCount) {
        LambdaUpdateWrapper<Document> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(Document::getId, documentId)
                .eq(Document::getStatus, DocumentStatus.PROCESSING.value())
                .set(Document::getStatus, DocumentStatus.COMPLETED.value())
                .set(Document::getChunkCount, chunkCount);
        if (documentMapper.update(null, wrapper) != 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "文档处理完成状态更新失败");
        }
    }

    @Override
    public void failProcessing(Long documentId) {
        LambdaUpdateWrapper<Document> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(Document::getId, documentId)
                .eq(Document::getStatus, DocumentStatus.PROCESSING.value())
                .set(Document::getStatus, DocumentStatus.FAILED.value());
        if (documentMapper.update(null, wrapper) != 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "文档处理失败状态更新失败");
        }
    }

    @Override
    public Document claimForDeletion(Long documentId, Long userId) {
        Document document = requireOwnedById(documentId, userId);
        LambdaUpdateWrapper<Document> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(Document::getId, documentId)
                .eq(Document::getUserId, userId)
                .eq(Document::getIsDeleted, 0)
                .in(Document::getStatus,
                        DocumentStatus.PENDING.value(),
                        DocumentStatus.COMPLETED.value(),
                        DocumentStatus.FAILED.value(),
                        DocumentStatus.DELETE_FAILED.value())
                .set(Document::getStatus, DocumentStatus.DELETING.value());
        if (documentMapper.update(null, wrapper) != 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "文档正在处理、删除或当前状态不允许删除");
        }
        document.setStatus(DocumentStatus.DELETING.value());
        return document;
    }

    @Override
    public void deletePhysicalFile(Document document) {
        if (document == null || document.getFilePath() == null || document.getFilePath().isBlank()) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "文档存储路径无效");
        }

        final Path target;
        try {
            target = Paths.get(document.getFilePath()).toAbsolutePath().normalize();
        } catch (RuntimeException invalidPath) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "文档存储路径无效", invalidPath);
        }
        if (!target.startsWith(uploadDir)) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "文档存储路径超出允许目录");
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ioFailure) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "文档物理文件删除失败", ioFailure);
        }
    }

    @Override
    public void completeDeletion(Long documentId) {
        LambdaUpdateWrapper<Document> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(Document::getId, documentId)
                .eq(Document::getStatus, DocumentStatus.DELETING.value())
                .eq(Document::getIsDeleted, 0)
                .set(Document::getIsDeleted, 1);
        if (documentMapper.update(null, wrapper) != 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "文档逻辑删除状态更新失败");
        }
    }

    @Override
    public void failDeletion(Long documentId) {
        LambdaUpdateWrapper<Document> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(Document::getId, documentId)
                .eq(Document::getStatus, DocumentStatus.DELETING.value())
                .eq(Document::getIsDeleted, 0)
                .set(Document::getStatus, DocumentStatus.DELETE_FAILED.value());
        if (documentMapper.update(null, wrapper) != 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "文档删除失败状态更新失败");
        }
    }

    private Document requireOwnedById(Long id, Long userId) {
        LambdaQueryWrapper<Document> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Document::getId, id)
                .eq(Document::getUserId, userId);
        Document document = documentMapper.selectOne(wrapper);
        if (document == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "文档不存在或无权限访问");
        }
        return document;
    }

    private String validateAndNormalizeName(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "上传文件不能为空");
        }
        if (file.getSize() > maxUploadBytes) {
            throw new BusinessException(HttpStatus.PAYLOAD_TOO_LARGE, "上传文件不能超过20MB");
        }
        String rawName = file.getOriginalFilename();
        if (rawName == null || rawName.isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "文件名不能为空");
        }
        String originalName = Paths.get(rawName).getFileName().toString();
        int dot = originalName.lastIndexOf('.');
        if (dot <= 0 || dot == originalName.length() - 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "文件缺少有效扩展名");
        }
        String suffix = originalName.substring(dot).toLowerCase(Locale.ROOT);
        if (!ALLOWED_SUFFIXES.contains(suffix)) {
            throw new BusinessException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "仅支持txt、md、markdown和pdf文件");
        }
        return originalName;
    }

    private void validatePage(int page, int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "page必须大于0，size必须在1到100之间");
        }
    }
}
