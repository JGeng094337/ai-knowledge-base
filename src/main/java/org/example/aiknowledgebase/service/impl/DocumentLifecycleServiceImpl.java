package org.example.aiknowledgebase.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.example.aiknowledgebase.client.AiServiceClient;
import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.dto.DocumentProcessResponse;
import org.example.aiknowledgebase.entity.Document;
import org.example.aiknowledgebase.service.DocumentLifecycleService;
import org.example.aiknowledgebase.service.DocumentService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
@Slf4j
public class DocumentLifecycleServiceImpl implements DocumentLifecycleService {
    private final DocumentService documentService;
    private final AiServiceClient aiServiceClient;

    public DocumentLifecycleServiceImpl(DocumentService documentService, AiServiceClient aiServiceClient) {
        this.documentService = documentService;
        this.aiServiceClient = aiServiceClient;
    }

    @Override
    public DocumentProcessResponse processDocument(Long documentId, Long kbId, Long userId) {
        Document document = documentService.claimForProcessing(documentId, kbId, userId);
        try {
            DocumentProcessResponse response = aiServiceClient.processDocument(document);
            validateResponse(document, response);
            documentService.completeProcessing(documentId, response.chunkCount());
            return response;
        } catch (RuntimeException primaryFailure) {
            try {
                documentService.failProcessing(documentId);
            } catch (RuntimeException stateFailure) {
                log.error("文档处理失败状态回写异常，文档ID={}", documentId, stateFailure);
            }
            throw primaryFailure;
        }
    }

    @Override
    public void deleteDocument(Long documentId, Long userId) {
        Document document = documentService.claimForDeletion(documentId, userId);
        try {
            aiServiceClient.deleteDocumentVectors(document.getId(), document.getKbId());
            documentService.deletePhysicalFile(document);
            documentService.completeDeletion(documentId);
        } catch (RuntimeException primaryFailure) {
            try {
                documentService.failDeletion(documentId);
            } catch (RuntimeException stateFailure) {
                log.error("文档删除失败状态回写异常，文档ID={}", documentId, stateFailure);
            }
            throw primaryFailure;
        }
    }

    private void validateResponse(Document document, DocumentProcessResponse response) {
        boolean valid = response != null
                && Objects.equals(document.getId(), response.documentId())
                && Objects.equals(document.getKbId().intValue(), response.kbId())
                && response.chunkCount() != null
                && response.chunkCount() > 0
                && "completed".equals(response.status());
        if (!valid) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "AI文档处理响应与请求不一致");
        }
    }
}
