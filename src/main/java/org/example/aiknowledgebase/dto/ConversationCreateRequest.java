package org.example.aiknowledgebase.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ConversationCreateRequest(
        @Positive(message = "kbId must be positive") Long kbId,
        @Size(max = 100, message = "title length cannot exceed 100") String title
) {
}
