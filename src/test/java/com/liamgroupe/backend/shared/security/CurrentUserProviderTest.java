package com.liamgroupe.backend.shared.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class CurrentUserProviderTest {

    private static final UUID USER_ID = UUID.fromString("3e709c2a-6c76-4542-8754-d0a3011c746f");
    private final CurrentUserProvider provider = new CurrentUserProvider();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void extractsTheUuidFromTheAuthenticatedUsersJwt() {
        authenticate(USER_ID.toString(), "ROLE_USER");

        assertThat(provider.getCurrentUserId()).contains(USER_ID);
        assertThat(provider.requireCurrentUserId()).isEqualTo(USER_ID);
        assertThat(provider.isAdmin()).isFalse();
    }

    @Test
    void recognizesTheAdminAuthority() {
        authenticate(USER_ID.toString(), "ROLE_ADMIN");

        assertThat(provider.isAdmin()).isTrue();
    }

    @Test
    void handlesAnAbsentAuthentication() {
        assertThat(provider.getCurrentUserId()).isEmpty();
        assertThat(provider.isAdmin()).isFalse();
        assertThatExceptionOfType(AuthenticationException.class).isThrownBy(provider::requireCurrentUserId);
    }

    @Test
    void refusesAnInvalidSubject() {
        authenticate("1-1-1-1-1", "ROLE_USER");

        assertThat(provider.getCurrentUserId()).isEmpty();
        assertThatExceptionOfType(AuthenticationException.class).isThrownBy(provider::requireCurrentUserId);
    }

    private void authenticate(String subject, String authority) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "ES256").subject(subject).build();
        var authentication = new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(authority)));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
