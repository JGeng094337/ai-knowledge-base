package org.example.aiknowledgebase.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Public Java API request. Internal file paths are resolved from documentId. */
public record DocumentProcessRequest(
        @NotNull(message = "documentId cannot be null")     //不为空
        @Positive(message = "documentId must be positive")      //必须是正数  >=0
        @JsonProperty("document_id")        //命名
        Long documentId,

        @NotNull(message = "kbId cannot be null")
        @Positive(message = "kbId must be positive")
        @JsonProperty("kb_id")
        Integer kbId
) {
}
