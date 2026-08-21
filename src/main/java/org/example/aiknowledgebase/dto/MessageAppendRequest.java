package org.example.aiknowledgebase.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record MessageAppendRequest(
        @NotNull(message = "conversationId cannot be null")
        @Positive(message = "conversationId must be positive")
        Long conversationId,
        @NotBlank(message = "role cannot be blank") String role,
        @NotBlank(message = "content cannot be blank")
        @Size(max = 20000, message = "content length cannot exceed 20000")
        String content
) {
}
