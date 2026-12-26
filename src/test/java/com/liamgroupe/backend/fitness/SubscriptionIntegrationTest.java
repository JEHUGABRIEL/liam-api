package com.liamgroupe.backend.fitness;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.liamgroupe.backend.fitness.entity.SubscriptionPlan;
import com.liamgroupe.backend.fitness.entity.SubscriptionStatus;
import com.liamgroupe.backend.fitness.entity.UserSubscription;
import com.liamgroupe.backend.fitness.repository.SubscriptionPlanRepository;
import com.liamgroupe.backend.fitness.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.ACTIVE;
import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.CANCELLED;
import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.EXPIRED;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "SHOP_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key"
})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class SubscriptionIntegrationTest {

    private static final String ENDPOINT = "/api/fitness/subscriptions";
    private static final String MY = ENDPOINT + "/my";
    private static final String HISTORY = MY + "/history";
    private static final String ADMIN = "/api/admin/fitness/subscriptions";
    private static final String ACTIVE_CONFLICT = "Un abonnement actif existe déjà. Annulez-le ou attendez son expiration.";
    private final UUID userId = UUID.randomUUID();
    private final UUID otherUser = UUID.randomUUID();
    private final List<Long> additionalPlanIds = new ArrayList<>();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private SubscriptionPlanRepository plans;
    @Autowired
    private UserSubscriptionRepository subscriptions;
    @MockBean
    private JwtDecoder decoder;

    private SubscriptionPlan plan;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> System.getenv("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> System.getenv("SHOP_TEST_DB_PASSWORD"));
    }

    @BeforeEach
    void preparePlanAndJwt() {
        plan = plans.saveAndFlush(new SubscriptionPlan("Mensuel", null, 30, new BigDecimal("25000.00")));
        when(decoder.decode("fitness-user")).thenReturn(Jwt.withTokenValue("fitness-user")
                .header("alg", "ES256").subject(userId.toString()).build());
        when(decoder.decode("other-fitness-user")).thenReturn(Jwt.withTokenValue("other-fitness-user")
                .header("alg", "ES256").subject(otherUser.toString()).build());
        when(decoder.decode("fitness-admin")).thenReturn(Jwt.withTokenValue("fitness-admin")
                .header("alg", "ES256").subject(otherUser.toString())
                .claim("app_metadata", Map.of("role", "admin")).build());
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM user_subscription WHERE user_id IN (?, ?)", userId, otherUser);
        if (plan != null) {
            plans.deleteById(plan.getId());
        }
        plans.deleteAllById(additionalPlanIds);
    }

    @Test
    void protectsTheAdminRoutes() throws Exception {
        mvc.perform(get(ADMIN)).andExpect(status().isUnauthorized());
        mvc.perform(authenticated(get(ADMIN))).andExpect(status().isForbidden());
        mvc.perform(authenticated(get(ADMIN + "/1"))).andExpect(status().isForbidden());
        mvc.perform(authenticated(patch(ADMIN + "/1/cancel"))).andExpect(status().isForbidden());
    }

    @Test
    void listsSubscriptionsWithPaginationAndCombinableFilters() throws Exception {
        var otherPlan = plans.saveAndFlush(new SubscriptionPlan("Trimestriel", null, 90, new BigDecimal("65000.00")));
        additionalPlanIds.add(otherPlan.getId());
        saveSubscription(otherUser, plan, EXPIRED, 1);
        saveSubscription(userId, otherPlan, CANCELLED, 2);
        var expected = saveSubscription(userId, plan, ACTIVE, 3);
        saveSubscription(otherUser, otherPlan, ACTIVE, 4);

        mvc.perform(asAdmin(get(ADMIN))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4)).andExpect(jsonPath("$.size").value(20));
        mvc.perform(asAdmin(get(ADMIN).param("page", "1").param("size", "1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPages").value(4)).andExpect(jsonPath("$.content[0].id").value(expected.getId()));
        mvc.perform(asAdmin(get(ADMIN).param("status", "ACTIVE"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.content[1].status").value("ACTIVE"));
        mvc.perform(asAdmin(get(ADMIN).param("planId", plan.getId().toString()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].planId").value(plan.getId()))
                .andExpect(jsonPath("$.content[1].planId").value(plan.getId()));
        mvc.perform(asAdmin(get(ADMIN).param("userId", userId.toString()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].userId").value(userId.toString()))
                .andExpect(jsonPath("$.content[1].userId").value(userId.toString()));
        mvc.perform(asAdmin(get(ADMIN).param("status", "ACTIVE").param("planId", plan.getId().toString())
                        .param("userId", userId.toString()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].id").value(expected.getId()));
        mvc.perform(asAdmin(get(ADMIN).param("size", "101"))).andExpect(status().isBadRequest());
    }

    @Test
    void returnsAdminDetailsAndReportsUnknownSubscriptions() throws Exception {
        var subscription = saveSubscription(userId, plan, ACTIVE, 1);
        mvc.perform(asAdmin(get(ADMIN + "/" + subscription.getId()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(subscription.getId()))
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.planId").value(plan.getId()))
                .andExpect(jsonPath("$.planName").value("Mensuel"))
                .andExpect(jsonPath("$.planPrice").value(25000.0))
                .andExpect(jsonPath("$.createdAt").value("2025-01-01T10:00:00Z"));

        mvc.perform(asAdmin(get(ADMIN + "/" + Long.MAX_VALUE))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        mvc.perform(asAdmin(patch(ADMIN + "/" + Long.MAX_VALUE + "/cancel"))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void cancelsAnActiveSubscriptionLogsTheReasonAndFreesItsOwnerToSubscribe(CapturedOutput output) throws Exception {
        var subscription = saveSubscription(userId, plan, ACTIVE, 1);
        String body = json.writeValueAsString(Map.of("reason", "Remboursement demandé\npar l’utilisateur"));
        mvc.perform(asAdmin(patch(ADMIN + "/" + subscription.getId() + "/cancel").contentType("application/json").content(body)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.reason").doesNotHaveJsonPath());
        assertThat(output.getOut()).contains("Cancelled fitness subscription id=" + subscription.getId() + " userId="
                + userId + " reason=Remboursement demandé par l’utilisateur");
        assertThat(subscriptions.findById(subscription.getId()).orElseThrow().getStatus()).isEqualTo(CANCELLED);
        mvc.perform(authenticated(request(plan.getId()))).andExpect(status().isCreated());
        assertThat(subscriptions.findByUserIdAndStatus(userId, ACTIVE).orElseThrow().getId()).isNotEqualTo(subscription.getId());
    }

    @Test
    void validatesTheLengthOfTheOptionalReason() throws Exception {
        var subscription = saveSubscription(userId, plan, ACTIVE, 1);
        String body = json.writeValueAsString(Map.of("reason", "x".repeat(501)));
        String cancel = ADMIN + "/" + subscription.getId() + "/cancel";
        mvc.perform(asAdmin(patch(cancel).contentType("application/json").content(body))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
        mvc.perform(asAdmin(patch(cancel))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @ParameterizedTest
    @EnumSource(value = SubscriptionStatus.class, names = {"EXPIRED", "CANCELLED"})
    void rejectsCancellingTerminalSubscriptions(SubscriptionStatus formerStatus) throws Exception {
        var subscription = saveSubscription(userId, plan, formerStatus, 1);
        mvc.perform(asAdmin(patch(ADMIN + "/" + subscription.getId() + "/cancel")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.message").value("Seul un abonnement ACTIVE peut être annulé. Statut actuel : " + formerStatus + "."));
        assertThat(subscriptions.findById(subscription.getId()).orElseThrow().getStatus()).isEqualTo(formerStatus);
    }

    @Test
    void requiresAuthenticationForBothReadRoutes() throws Exception {
        mvc.perform(get(MY)).andExpect(status().isUnauthorized());
        mvc.perform(get(HISTORY)).andExpect(status().isUnauthorized());
    }

    @Test
    void returnsOnlyTheActiveSubscriptionOfEachJwtSubject() throws Exception {
        var own = saveSubscription(userId, ACTIVE, 2);
        var other = saveSubscription(otherUser, ACTIVE, 3);

        mvc.perform(authenticated(get(MY).param("userId", otherUser.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(own.getId()))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.userId").doesNotHaveJsonPath());
        mvc.perform(get(MY).header(AUTHORIZATION, "Bearer other-fitness-user"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(other.getId()))
                .andExpect(jsonPath("$.userId").doesNotHaveJsonPath());
    }

    @Test
    void returnsTheSpecificApiErrorWhenTheUserHasNoActiveSubscription() throws Exception {
        saveSubscription(userId, EXPIRED, 1);
        saveSubscription(otherUser, ACTIVE, 2);

        mvc.perform(authenticated(get(MY))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("NO_ACTIVE_SUBSCRIPTION"))
                .andExpect(jsonPath("$.path").value(MY));
    }

    @Test
    void ordersAndPaginatesOnlyTheJwtSubjectsHistory() throws Exception {
        var expired = saveSubscription(userId, EXPIRED, 1);
        var cancelled = saveSubscription(userId, CANCELLED, 2);
        var active = saveSubscription(userId, ACTIVE, 3);
        var other = saveSubscription(otherUser, ACTIVE, 4);

        mvc.perform(authenticated(get(HISTORY))).andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].id").value(active.getId()))
                .andExpect(jsonPath("$.content[1].id").value(cancelled.getId()))
                .andExpect(jsonPath("$.content[2].id").value(expired.getId()))
                .andExpect(jsonPath("$.content[0].userId").doesNotHaveJsonPath());
        mvc.perform(authenticated(get(HISTORY).param("size", "2").param("page", "1")
                        .param("userId", otherUser.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(expired.getId()));
        mvc.perform(get(HISTORY).header(AUTHORIZATION, "Bearer other-fitness-user"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(other.getId()));
    }

    @ParameterizedTest
    @CsvSource({"page,-1", "size,0", "size,101"})
    void rejectsInvalidHistoryPagination(String param, String value) throws Exception {
        mvc.perform(authenticated(get(HISTORY).param(param, value)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void requiresAuthentication() throws Exception {
        mvc.perform(request(plan.getId())).andExpect(status().isUnauthorized());
        assertThat(subscriptions.findByUserIdAndStatus(userId, ACTIVE)).isEmpty();
    }

    @Test
    void createsTheSubscriptionForTheJwtSubjectAndRejectsASecondOne() throws Exception {
        var response = mvc.perform(authenticated(post(ENDPOINT).contentType("application/json").content("""
                {"planId":%d,"userId":"%s","planPrice":1}
                """.formatted(plan.getId(), otherUser))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.planId").value(plan.getId()))
                .andExpect(jsonPath("$.planName").value("Mensuel"))
                .andExpect(jsonPath("$.planPrice").value(25000.0))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.userId").doesNotHaveJsonPath())
                .andReturn().getResponse();
        var body = json.readTree(response.getContentAsByteArray());
        assertThat(LocalDate.parse(body.get("endDate").asText()))
                .isEqualTo(LocalDate.parse(body.get("startDate").asText()).plusDays(30));
        var saved = subscriptions.findById(body.get("id").asLong()).orElseThrow();
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(subscriptions.findByUserIdAndStatus(otherUser, ACTIVE)).isEmpty();

        mvc.perform(authenticated(request(plan.getId()))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value(ACTIVE_CONFLICT));
    }

    @Test
    void rejectsUnknownAndInactivePlans() throws Exception {
        mvc.perform(authenticated(request(Long.MAX_VALUE))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
        plan.setActive(false);
        plans.saveAndFlush(plan);
        mvc.perform(authenticated(request(plan.getId()))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
    }

    @ParameterizedTest
    @EnumSource(value = SubscriptionStatus.class, names = {"EXPIRED", "CANCELLED"})
    void allowsASeparateSubscriptionAfterAFormerOne(SubscriptionStatus formerStatus) throws Exception {
        var previous = new UserSubscription(userId, plan, LocalDate.of(2025, 1, 15), LocalDate.of(2025, 2, 14));
        previous.setStatus(formerStatus);
        subscriptions.saveAndFlush(previous);

        mvc.perform(authenticated(request(plan.getId()))).andExpect(status().isCreated());

        var active = subscriptions.findByUserIdAndStatus(userId, ACTIVE).orElseThrow();
        assertThat(active.getId()).isNotEqualTo(previous.getId());
        assertThat(subscriptions.findById(previous.getId()).orElseThrow().getStatus()).isEqualTo(formerStatus);
    }

    @Test
    void allowsOnlyOneOfTwoConcurrentRequestsForTheSameUser() throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<Integer> subscribe = () -> {
            ready.countDown();
            assertThat(start.await(10, SECONDS)).isTrue();
            return mvc.perform(authenticated(request(plan.getId()))).andReturn().getResponse().getStatus();
        };

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(subscribe);
            var second = executor.submit(subscribe);
            try {
                assertThat(ready.await(10, SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            assertThat(List.of(first.get(20, SECONDS), second.get(20, SECONDS))).containsExactlyInAnyOrder(201, 409);
        }

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_subscription WHERE user_id = ? AND status = 'ACTIVE'",
                Long.class, userId)).isEqualTo(1L);
    }

    private static MockHttpServletRequestBuilder request(Long planId) {
        return post(ENDPOINT).contentType("application/json").content("{\"planId\":" + planId + "}");
    }

    private UserSubscription saveSubscription(UUID owner, SubscriptionStatus status, int createdDay) {
        var subscription = new UserSubscription(owner, plan, LocalDate.of(2025, 1, 15), LocalDate.of(2025, 2, 14));
        subscription.setStatus(status);
        var saved = subscriptions.saveAndFlush(subscription);
        jdbc.update("UPDATE user_subscription SET created_at = ? WHERE id = ?", LocalDateTime.of(2025, 1, createdDay, 10, 0),
                saved.getId());
        return saved;
    }

    private UserSubscription saveSubscription(UUID owner, SubscriptionPlan fixturePlan, SubscriptionStatus status, int createdDay) {
        var start = LocalDate.of(2025, 1, 15);
        var subscription = new UserSubscription(owner, fixturePlan, start, start.plusDays(fixturePlan.getDurationDays()));
        subscription.setStatus(status);
        var saved = subscriptions.saveAndFlush(subscription);
        jdbc.update("UPDATE user_subscription SET created_at = ? WHERE id = ?",
                LocalDateTime.of(2025, 1, createdDay, 10, 0), saved.getId());
        return saved;
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer fitness-admin");
    }

    private static MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer fitness-user");
    }
}
