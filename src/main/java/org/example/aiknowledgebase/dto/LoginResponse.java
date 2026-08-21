package org.example.aiknowledgebase.dto;

import org.example.aiknowledgebase.entity.User;

public record LoginResponse(String token, UserResponse user) {
    public static LoginResponse of(String token, User user) {
        return new LoginResponse(token, UserResponse.from(user));
    }
}
