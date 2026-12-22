package com.liamgroupe.backend.auth.dto;

import java.util.UUID;

public record UserInfoResponse(UUID id, String email, Role role) {

    public enum Role {
        USER,
        ADMIN
    }
}
