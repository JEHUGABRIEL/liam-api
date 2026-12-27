package com.liamgroupe.backend.shared.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

class LocalSupabaseTest {

    @Test
    void allowsOnlyTheDedicatedLoopbackOriginInTheE2eProfile() {
        MockEnvironment environment = new MockEnvironment();
        URI local = URI.create("http://127.0.0.1:55321");

        assertThat(LocalSupabase.allowsHttp(environment, local)).isFalse();
        environment.setActiveProfiles("e2e");
        assertThat(LocalSupabase.allowsHttp(environment, local)).isTrue();
        assertThat(LocalSupabase.allowsHttp(environment, URI.create("http://127.0.0.1:54321"))).isFalse();
        assertThat(LocalSupabase.allowsHttp(environment, URI.create("http://example.com:55321"))).isFalse();
        environment.setActiveProfiles("e2e", "prod");
        assertThat(LocalSupabase.allowsHttp(environment, local)).isFalse();
    }

    @Test
    void allowsOnlyTheDevelopmentLoopbackOriginInTheDevProfile() {
        MockEnvironment environment = new MockEnvironment();
        URI local = URI.create("http://127.0.0.1:54321");

        environment.setActiveProfiles("dev");
        assertThat(LocalSupabase.allowsHttp(environment, local)).isTrue();
        assertThat(LocalSupabase.allowsHttp(environment, URI.create("http://127.0.0.1:55321"))).isFalse();
        environment.setActiveProfiles("dev", "prod");
        assertThat(LocalSupabase.allowsHttp(environment, local)).isFalse();
    }
}
