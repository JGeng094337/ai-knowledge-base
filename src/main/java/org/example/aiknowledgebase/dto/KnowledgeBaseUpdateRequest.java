package org.example.aiknowledgebase.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record KnowledgeBaseUpdateRequest(
        @NotNull(message = "id cannot be null")
        @Positive(message = "id must be positive")
        Long id,
        @NotBlank(message = "name cannot be blank")
        @Size(max = 100, message = "name length cannot exceed 100")
        String name,
        @Size(max = 1000, message = "description length cannot exceed 1000")
        String description
) {
}
