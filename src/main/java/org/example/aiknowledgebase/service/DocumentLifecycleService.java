package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.dto.DocumentProcessResponse;

public interface DocumentLifecycleService {
    DocumentProcessResponse processDocument(Long documentId, Long kbId, Long userId);

    void deleteDocument(Long documentId, Long userId);
}
