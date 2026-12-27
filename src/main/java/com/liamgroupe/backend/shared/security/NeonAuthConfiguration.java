package com.liamgroupe.backend.shared.security;

import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.LocatorAdapter;
import io.jsonwebtoken.security.Jwks;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.security.Key;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Configuration(proxyBeanMethods = false)
@Profile("neon-poc & !prod")
class NeonAuthConfiguration {

    @Bean
    JwtDecoder neonDecoder(RestClient.Builder restClient, @Value("${liam.neon.auth-url}") URI authUrl) {
        String issuer = authUrl.getScheme() + "://" + authUrl.getAuthority();
        var keyLocator = new NeonKeys(restClient.build(), URI.create(authUrl + "/.well-known/jwks.json"));
        var parser = Jwts.parser().keyLocator(keyLocator).requireIssuer(issuer)
                .requireAudience(issuer).require("role", "authenticated").build();
        return token -> {
            try {
                var signed = parser.parseSignedClaims(token);
                var claims = signed.getPayload();
                if (claims.getExpiration() == null || CurrentUserProvider.parseUuid(claims.getSubject()).isEmpty()
                        || !Boolean.TRUE.equals(claims.get("emailVerified")) || Boolean.TRUE.equals(claims.get("banned"))) {
                    throw new BadJwtException("Invalid Neon token");
                }
                return new Jwt(token, claims.getIssuedAt() == null ? null : claims.getIssuedAt().toInstant(),
                        claims.getExpiration().toInstant(), signed.getHeader(), claims);
            } catch (JwtException | IllegalArgumentException | RestClientException e) {
                throw new BadJwtException("Invalid Neon token", e);
            }
        };
    }

    @Bean
    JwtAuthenticationConverter neonAuthenticationConverter(@Value("${liam.neon.admin-ids}") String adminIds) {
        var allowedAdmins = Arrays.stream(adminIds.split(",")).map(String::strip)
                .map(UUID::fromString).collect(Collectors.toUnmodifiableSet());
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> List.of(new SimpleGrantedAuthority(
                allowedAdmins.contains(UUID.fromString(jwt.getSubject())) ? "ROLE_ADMIN" : "ROLE_USER")));
        return converter;
    }

    private static final class NeonKeys extends LocatorAdapter<Key> {
        private final RestClient restClient;
        private final URI jwks;
        private Map<String, Key> keys = Map.of();
        private Instant refreshAfter = Instant.EPOCH;

        private NeonKeys(RestClient restClient, URI jwks) {
            this.restClient = restClient;
            this.jwks = jwks;
        }

        @Override
        public synchronized Key locate(JwsHeader header) {
            if (!"EdDSA".equals(header.getAlgorithm()) || header.getKeyId() == null) {
                throw new BadJwtException("Unsupported Neon token header");
            }
            var now = Instant.now();
            if (now.isAfter(refreshAfter)) {
                String json = restClient.get().uri(jwks).retrieve().body(String.class);
                var refreshed = new HashMap<String, Key>();
                for (var jwk : Jwks.setParser().build().parse(json).getKeys()) {
                    if ("EdDSA".equals(jwk.getAlgorithm()) && "Ed25519".equals(jwk.get("crv"))) {
                        refreshed.put(jwk.getId(), jwk.toKey());
                    }
                }
                keys = Map.copyOf(refreshed);
                refreshAfter = now.plusSeconds(60);
            }
            var key = keys.get(header.getKeyId());
            if (key == null) {
                throw new BadJwtException("Unknown Neon signing key");
            }
            return key;
        }
    }
}
