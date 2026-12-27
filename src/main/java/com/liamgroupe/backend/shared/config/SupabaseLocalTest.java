package com.liamgroupe.backend.shared.config;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.net.URI;

public final class SupabaseLocalTest {

    private SupabaseLocalTest() {
    }

    public static boolean allowsHttp(Environment environment, URI projectUrl) {
        return environment.acceptsProfiles(Profiles.of("e2e & !prod"))
                && "http".equalsIgnoreCase(projectUrl.getScheme())
                && "127.0.0.1".equals(projectUrl.getHost())
                && projectUrl.getPort() == 55321;
    }
}
