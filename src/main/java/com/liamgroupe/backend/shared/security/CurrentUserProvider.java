package com.liamgroupe.backend.shared.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class CurrentUserProvider {

    public Optional<UUID> getCurrentUserId() {
        return currentJwt().map(JwtAuthenticationToken::getToken).flatMap(jwt -> parseUuid(jwt.getSubject()));
    }

    public UUID requireCurrentUserId() {
        return getCurrentUserId().orElseThrow(
                () -> new AuthenticationCredentialsNotFoundException("Authentification requise."));
    }

    public Optional<String> getCurrentUserEmail() {
        return currentJwt().map(JwtAuthenticationToken::getToken)
                .map(jwt -> jwt.getClaims().get("email"))
                .flatMap(email -> email instanceof String value && !value.isBlank()
                        ? Optional.of(value) : Optional.empty());
    }

    public boolean isAdmin() {
        return currentJwt().stream()
                .flatMap(authentication -> authentication.getAuthorities().stream())
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    private static Optional<JwtAuthenticationToken> currentJwt() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt
                && jwt.isAuthenticated()) {
            return Optional.of(jwt);
        }
        return Optional.empty();
    }

    static Optional<UUID> parseUuid(String subject) {
        if (subject == null) {
            return Optional.empty();
        }
        try {
            UUID uuid = UUID.fromString(subject);
            return uuid.toString().equalsIgnoreCase(subject) ? Optional.of(uuid) : Optional.empty();
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }
}
