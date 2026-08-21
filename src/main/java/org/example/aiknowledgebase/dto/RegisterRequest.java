package org.example.aiknowledgebase.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "username cannot be blank")
        @Size(min = 3, max = 50, message = "username length must be between 3 and 50")
        String username,

        @NotBlank(message = "password cannot be blank")
        @Size(min = 8, max = 72, message = "password length must be between 8 and 72")
        String password,

        @Email(message = "email format is invalid")
        @Size(max = 100, message = "email length cannot exceed 100")
        String email
) {
}
