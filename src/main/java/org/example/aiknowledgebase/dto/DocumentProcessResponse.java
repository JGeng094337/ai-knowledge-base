package org.example.aiknowledgebase.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 文档处理接口响应 DTO。
 *
 * 对应 Python ProcessDocumentResponse 的字段：
 * - document_id → documentId
 * - kb_id → kbId
 * - chunk_count → chunkCount
 * - status → status
 */
public record DocumentProcessResponse(
        /**
         * MySQL 中的文档 ID，用于确认这次处理结果属于哪一条 Document 记录。
         */
        @JsonProperty("document_id")
        Long documentId,

        /**
         * 知识库 ID。
         */
        @JsonProperty("kb_id")
        Integer kbId,

        /**
         * 文档切分后的 chunk 数量。
         */
        @JsonProperty("chunk_count")
        Integer chunkCount,

        /**
         * 处理状态，正常情况是 "completed"。
         */
        String status
) {
}
