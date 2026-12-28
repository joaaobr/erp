package com.comercialhub.user.dto;

import com.comercialhub.user.User;

import java.util.UUID;

public record UserResponse(
        UUID id,
        String name,
        String email,
        String status
) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getStatus().name());
    }
}
