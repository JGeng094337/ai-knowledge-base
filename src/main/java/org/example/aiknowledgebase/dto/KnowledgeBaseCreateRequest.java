package org.example.aiknowledgebase.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record KnowledgeBaseCreateRequest(
        @NotBlank(message = "name cannot be blank")
        @Size(max = 100, message = "name length cannot exceed 100")
        String name,
        @Size(max = 1000, message = "description length cannot exceed 1000")
        String description
) {
}
