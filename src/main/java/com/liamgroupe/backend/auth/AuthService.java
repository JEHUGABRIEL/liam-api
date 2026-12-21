package com.liamgroupe.backend.auth;

import com.liamgroupe.backend.auth.dto.UserInfoResponse;
import com.liamgroupe.backend.auth.dto.UserInfoResponse.Role;
import com.liamgroupe.backend.shared.security.CurrentUserProvider;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class AuthService {

    private final CurrentUserProvider currentUser;

    public AuthService(CurrentUserProvider currentUser) {
        this.currentUser = currentUser;
    }

    public UserInfoResponse getCurrentUser() {
        UUID id = currentUser.requireCurrentUserId();
        String email = currentUser.getCurrentUserEmail().orElseThrow(
                () -> new AuthenticationCredentialsNotFoundException("Le JWT doit contenir une adresse email."));
        Role role = currentUser.isAdmin() ? Role.ADMIN : Role.USER;
        return new UserInfoResponse(id, email, role);
    }
}
