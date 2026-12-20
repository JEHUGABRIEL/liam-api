package com.liamgroupe.backend.shared.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

@Validated
@ConfigurationProperties(prefix = "supabase")
public record SupabaseProperties(
        @NotNull URI url,
        @NotNull URI jwksUrl,
        @NotBlank String serviceRoleKey
) {
    @Override
    public String toString() {
        return "SupabaseProperties[url=" + url + ", jwksUrl=" + jwksUrl + ", serviceRoleKey=[redacted]]";
    }
}
