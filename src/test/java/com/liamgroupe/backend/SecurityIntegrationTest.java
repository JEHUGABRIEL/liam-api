package com.liamgroupe.backend;

import com.liamgroupe.backend.fitness.SubscriptionPlanService;
import com.liamgroupe.backend.fitness.SubscriptionService;
import com.liamgroupe.backend.fitness.repository.UserSubscriptionRepository;
import com.liamgroupe.backend.pageant.ContestantRegistrationService;
import com.liamgroupe.backend.pageant.PageantEditionService;
import com.liamgroupe.backend.restaurant.RestaurantOrderService;
import com.liamgroupe.backend.restaurant.repository.RestaurantMenuItemRepository;
import com.liamgroupe.backend.restaurant.repository.RestaurantOrderRepository;
import com.liamgroupe.backend.shop.ShopOrderService;
import com.liamgroupe.backend.shop.dto.ShopOrderPublicResponse;
import com.liamgroupe.backend.shop.entity.ShopOrderStatus;
import com.liamgroupe.backend.shop.repository.ShopOrderRepository;
import com.liamgroupe.backend.shop.repository.ShopProductRepository;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.SET_COOKIE;
import static org.springframework.http.HttpHeaders.WWW_AUTHENTICATE;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("prod")
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration",
        "spring.flyway.enabled=false",
        "liam.cors.allowed-origins=https://frontend.example.test",
        "supabase.url=https://example.supabase.co",
        "supabase.service-role-key=storage-test-key"
})
@AutoConfigureMockMvc
@Import(SecurityIntegrationTest.TestEndpoints.class)
@MockBean({RestaurantOrderService.class, RestaurantOrderRepository.class, RestaurantMenuItemRepository.class,
        SubscriptionPlanService.class, SubscriptionService.class, PageantEditionService.class,
        ContestantRegistrationService.class, UserSubscriptionRepository.class, ShopOrderRepository.class,
        ShopProductRepository.class})
class SecurityIntegrationTest {

    @MockBean
    private ShopOrderService shopOrders;

    private static final String ISSUER = "https://example.supabase.co/auth/v1";
    private static final String JWKS_PATH = "/auth/v1/.well-known/jwks.json";
    private static final String SUBJECT = "3e709c2a-6c76-4542-8754-d0a3011c746f";
    private static final String EMAIL = "auth-test@example.com";
    private static final String PROTECTED = "/api/test-protected";
    private static final String ADMIN = "/api/admin/test-protected";
    private static final String ME = "/api/auth/me";

    private static final ECKey EC_KEY;
    private static final RSAKey RSA_KEY;
    private static final HttpServer JWKS_SERVER;

    static {
        try {
            EC_KEY = new ECKeyGenerator(Curve.P_256).keyID("test-es256").generate();
            RSA_KEY = new RSAKeyGenerator(2048).keyID("test-rs256").generate();
            byte[] keys = new JWKSet(List.of(EC_KEY.toPublicJWK(), RSA_KEY.toPublicJWK()))
                    .toString().getBytes(StandardCharsets.UTF_8);
            JWKS_SERVER = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            JWKS_SERVER.createContext(JWKS_PATH, exchange -> {
                try (exchange) {
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, keys.length);
                    exchange.getResponseBody().write(keys);
                }
            });
            JWKS_SERVER.start();
        } catch (Exception error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void configureJwks(DynamicPropertyRegistry registry) {
        registry.add("supabase.jwks-url",
                () -> "http://127.0.0.1:" + JWKS_SERVER.getAddress().getPort() + JWKS_PATH);
    }

    @AfterAll
    static void stopJwksServer() {
        JWKS_SERVER.stop(0);
    }

    @Test
    void exposesTheExactHealthResponseWithoutAuthentication() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"status\":\"UP\"}", true))
                .andExpect(header().doesNotExist(SET_COOKIE));
    }

    @Test
    void allowsTheConfiguredFrontendToSendTheBearerHeader() throws Exception {
        mvc.perform(options("/api/fitness/subscriptions/my")
                        .header("Origin", "https://frontend.example.test")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://frontend.example.test"))
                .andExpect(header().string("Access-Control-Allow-Headers", "Authorization"));
        mvc.perform(options("/api/fitness/subscriptions/my")
                        .header("Origin", "https://other.example.test")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api", "/api/info", "/actuator", "/actuator/health",
            "/api/health/liveness", "/api/health/readiness"})
    void hidesTheOtherActuatorRoutes(String path) throws Exception {
        mvc.perform(get(path).header(AUTHORIZATION, bearer("user")))
                .andExpect(status().isNotFound());
    }

    @Test
    void acceptsTheUserTokenOnAnAuthenticatedRouteWithoutCreatingASession() throws Exception {
        mvc.perform(get(PROTECTED).header(AUTHORIZATION, bearer("user")))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(SET_COOKIE));
    }

    @Test
    void deniesTheUserOnTheAdminRouteWithTheSharedContract() throws Exception {
        mvc.perform(get(ADMIN).header(AUTHORIZATION, bearer("user")))
                .andExpect(status().isForbidden())
                .andExpect(header().string(WWW_AUTHENTICATE, startsWith("Bearer")))
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.message").value("Accès refusé."))
                .andExpect(jsonPath("$.path").value(ADMIN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"admin", "ADMIN"})
    void usesTheSameTrustedAdminRoleForAuthorizationAndCurrentUser(String role) throws Exception {
        String token = signEs256(currentUserClaims().claim("email", EMAIL)
                .claim("app_metadata", Map.of("role", role)).build());
        mvc.perform(get(ADMIN).header(AUTHORIZATION, token))
                .andExpect(status().isOk());
        mvc.perform(get(ME).header(AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void rejectsAnAbsentOrMalformedBearerToken() throws Exception {
        mvc.perform(get(PROTECTED))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(WWW_AUTHENTICATE, startsWith("Bearer")))
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"))
                .andExpect(jsonPath("$.message").value("Authentification requise."))
                .andExpect(jsonPath("$.path").value(PROTECTED));
        mvc.perform(get(PROTECTED).header(AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void rejectsAnExpiredToken() throws Exception {
        var expired = claims(ISSUER, "authenticated", "authenticated", Instant.now().minusSeconds(1)).build();
        mvc.perform(get(PROTECTED).header(AUTHORIZATION, signEs256(expired)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsOtherIssuersAudiencesAndServiceRoles() throws Exception {
        Instant future = Instant.now().plusSeconds(120);
        List<JWTClaimsSet> invalid = List.of(
                claims("https://other.supabase.co/auth/v1", "authenticated", "authenticated", future).build(),
                claims(ISSUER, "anon", "authenticated", future).build(),
                claims(ISSUER, "authenticated", "service_role", future).build());
        for (JWTClaimsSet token : invalid) {
            mvc.perform(get(PROTECTED).header(AUTHORIZATION, signEs256(token)))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void rejectsRs256EvenWhenThePublicKeyIsPresentInTheJwks() throws Exception {
        JWTClaimsSet claims = claims(ISSUER, "authenticated", "authenticated", Instant.now().plusSeconds(120)).build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(RSA_KEY.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(RSA_KEY));

        mvc.perform(get(PROTECTED).header(AUTHORIZATION, "Bearer " + jwt.serialize()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void ignoresUserEditableMetadataWhenAssigningRoles() throws Exception {
        var claims = claims(ISSUER, "authenticated", "authenticated", Instant.now().plusSeconds(120))
                .claim("user_metadata", Map.of("role", "ADMIN"))
                .claim("email", EMAIL)
                .build();

        mvc.perform(get(ADMIN).header(AUTHORIZATION, signEs256(claims)))
                .andExpect(status().isForbidden());
        mvc.perform(get(ME).header(AUTHORIZATION, signEs256(claims)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/pageant/editions/current", "/api/pageant/editions/current/contestants", "/api/fitness/plans"})
    void allowsOnlyThePublicGetRoutes(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk());
        mvc.perform(post(path)).andExpect(status().isUnauthorized());
    }

    @Test
    void allowsPublicPageantRegistration() throws Exception {
        mvc.perform(post("/api/pageant/register").contentType("application/json").content("""
                {"fullName":"Candidate de test","phone":"23675123456","birthDate":"1998-05-12","city":"Bangui"}
                """)).andExpect(status().isCreated());
    }

    @Test
    void allowsReadingAGuestShopOrderWithoutAuthentication() throws Exception {
        String orderNo = "ORD-20250115-0001";
        String path = "/api/shop/orders/" + orderNo;
        when(shopOrders.findByOrderNo(orderNo)).thenReturn(new ShopOrderPublicResponse(orderNo,
                ShopOrderStatus.PENDING_WHATSAPP, BigDecimal.ZERO, Instant.parse("2025-01-15T10:30:00Z"), List.of()));

        mvc.perform(get(path)).andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNo").value(orderNo));
        mvc.perform(post(path)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/shop/orders/guest", "/api/restaurant/orders/guest"})
    void reachesGuestOrderValidationWithoutAuthentication(String path) throws Exception {
        mvc.perform(post(path).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void returnsTheCurrentUsersIdentityFromTheJwt() throws Exception {
        String token = signEs256(currentUserClaims().claim("email", EMAIL).build());

        mvc.perform(get(ME).header(AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"id":"%s","email":"%s","role":"USER"}
                        """.formatted(SUBJECT, EMAIL), true));
    }

    @Test
    void requiresABearerTokenOnTheCurrentUserRoute() throws Exception {
        mvc.perform(get(ME))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(WWW_AUTHENTICATE, startsWith("Bearer")))
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"))
                .andExpect(jsonPath("$.message").value("Authentification requise."))
                .andExpect(jsonPath("$.path").value(ME));
    }

    @Test
    void rejectsAnExpiredTokenOnTheCurrentUserRoute() throws Exception {
        var token = claims(ISSUER, "authenticated", "authenticated", Instant.now().minusSeconds(1))
                .claim("email", EMAIL).build();
        mvc.perform(get(ME).header(AUTHORIZATION, signEs256(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void requiresAnEmailOnlyOnTheCurrentUserRoute(String email) throws Exception {
        String token = signEs256(currentUserClaims().claim("email", email).build());
        mvc.perform(get(ME).header(AUTHORIZATION, token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        mvc.perform(get(PROTECTED).header(AUTHORIZATION, token))
                .andExpect(status().isOk());
    }

    private static String bearer(String appRole) throws Exception {
        return signEs256(currentUserClaims()
                .claim("app_metadata", Map.of("role", appRole))
                .build());
    }

    private static JWTClaimsSet.Builder currentUserClaims() {
        return claims(ISSUER, "authenticated", "authenticated", Instant.now().plusSeconds(120));
    }

    private static JWTClaimsSet.Builder claims(String issuer, String audience, String role, Instant expiry) {
        return new JWTClaimsSet.Builder().issuer(issuer).subject(SUBJECT).audience(audience)
                .claim("role", role).issueTime(Date.from(Instant.now().minusSeconds(120)))
                .expirationTime(Date.from(expiry));
    }

    private static String signEs256(JWTClaimsSet claims) throws Exception {
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(EC_KEY.getKeyID()).build(), claims);
        jwt.sign(new ECDSASigner(EC_KEY));
        return "Bearer " + jwt.serialize();
    }

    @RestController
    @TestComponent
    static class TestEndpoints {

        @GetMapping({PROTECTED, ADMIN})
        String getEndpoint() {
            return "ok";
        }

    }
}
