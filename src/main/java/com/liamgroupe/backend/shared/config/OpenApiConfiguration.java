package com.liamgroupe.backend.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.util.List;

@Configuration(proxyBeanMethods = false)
@Profile("staging & !prod")
class OpenApiConfiguration {

    private static final String JWT_SCHEME = "supabaseJwt";

    @Bean
    OpenAPI liamApi() {
        return new OpenAPI().info(new Info().title("LIAM Groupe API").version("1.0.0")
                .description("Les opérations d’administration demandent un JWT Supabase avec le rôle ADMIN."))
                .servers(List.of(new Server().url("/")))
                .components(new Components().addSecuritySchemes(JWT_SCHEME,
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }

    @Bean
    OpenApiCustomizer describeAuthentication() {
        return api -> api.getPaths().forEach((path, item) -> {
            if (path.startsWith("/api/admin/") || path.equals("/api/auth/me")
                    || path.startsWith("/api/fitness/subscriptions")) {
                item.readOperations().forEach(operation -> operation.addSecurityItem(new SecurityRequirement().addList(JWT_SCHEME)));
            } else if (path.equals("/api/pageant/register")) {
                item.getPost().setSecurity(List.of(new SecurityRequirement(), new SecurityRequirement().addList(JWT_SCHEME)));
            }
        });
    }
}
