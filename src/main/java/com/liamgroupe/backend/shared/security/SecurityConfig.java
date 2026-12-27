package com.liamgroupe.backend.shared.security;

import com.liamgroupe.backend.shared.config.SupabaseProperties;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationConverter converter,
            SecurityErrorHandler errors, Environment environment) throws Exception {
        boolean stagingDocumentation = environment.acceptsProfiles(Profiles.of("staging & !prod"));
        return http
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml")
                        .access((authentication, context) -> new AuthorizationDecision(stagingDocumentation))
                        .requestMatchers(HttpMethod.GET,
                                "/api/health",
                                "/api/shop/products",
                                "/api/restaurant/menu",
                                "/api/shop/orders/{orderNo}",
                                "/api/restaurant/orders/{orderNo}",
                                "/api/pageant/editions/current",
                                "/api/pageant/editions/current/contestants",
                                "/api/fitness/plans").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/shop/orders/guest",
                                "/api/restaurant/orders/guest",
                                "/api/pageant/register",
                                "/api/pageant/photos/upload-url").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                .build();
    }

    @Bean
    @Profile("!neon-poc | prod")
    JwtDecoder jwtDecoder(SupabaseProperties properties) {
        String issuer = properties.url().resolve("/auth/v1").toString();
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withJwkSetUri(properties.jwksUrl().toString())
                .jwsAlgorithm(SignatureAlgorithm.ES256)
                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<Jwt>(
                new JwtTimestampValidator(Duration.ZERO),
                new JwtIssuerValidator(issuer),
                SecurityConfig::validateUserToken));
        return decoder;
    }

    @Bean
    @Profile("!neon-poc | prod")
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Object role = jwt.getClaims().get("app_metadata") instanceof Map<?, ?> metadata
                    ? metadata.get("role") : null;
            boolean administrator = "admin".equals(role) || "ADMIN".equals(role);
            return List.of(new SimpleGrantedAuthority(administrator ? "ROLE_ADMIN" : "ROLE_USER"));
        });
        return converter;
    }

    private static OAuth2TokenValidatorResult validateUserToken(Jwt jwt) {
        List<String> audiences = jwt.getAudience();
        String role = jwt.getClaimAsString("role");
        if (audiences == null || !audiences.contains("authenticated") || !"authenticated".equals(role)
                || jwt.getExpiresAt() == null || CurrentUserProvider.parseUuid(jwt.getSubject()).isEmpty()) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        }
        return OAuth2TokenValidatorResult.success();
    }

}
