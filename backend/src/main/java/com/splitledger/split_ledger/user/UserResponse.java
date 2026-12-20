package com.splitledger.split_ledger.user;

import java.time.Instant;

public record UserResponse(Long id, String name, String email, Instant createdAt) {
    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getName(), u.getEmail(), u.getCreatedAt());
    }
}