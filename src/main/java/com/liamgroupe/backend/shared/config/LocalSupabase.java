package com.liamgroupe.backend.shared.config;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.net.URI;

public final class LocalSupabase {

    private LocalSupabase() {
    }

    public static boolean allowsHttp(Environment environment, URI projectUrl) {
        if (!"http".equalsIgnoreCase(projectUrl.getScheme()) || !"127.0.0.1".equals(projectUrl.getHost())) {
            return false;
        }
        return (projectUrl.getPort() == 54321 && environment.acceptsProfiles(Profiles.of("dev & !prod")))
                || (projectUrl.getPort() == 55321 && environment.acceptsProfiles(Profiles.of("e2e & !prod")));
    }
}
