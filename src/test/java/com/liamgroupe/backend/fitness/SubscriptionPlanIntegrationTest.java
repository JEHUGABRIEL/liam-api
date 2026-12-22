package com.liamgroupe.backend.fitness;

import com.liamgroupe.backend.fitness.entity.SubscriptionPlan;
import com.liamgroupe.backend.fitness.entity.UserSubscription;
import com.liamgroupe.backend.fitness.repository.SubscriptionPlanRepository;
import com.liamgroupe.backend.fitness.repository.UserSubscriptionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.ACTIVE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "SHOP_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key"
})
@AutoConfigureMockMvc
@Transactional
class SubscriptionPlanIntegrationTest {

    private static final String PUBLIC = "/api/fitness/plans";
    private static final String ADMIN = "/api/admin/fitness/plans";
    private static final String CREATE_BODY = """
            {"name":"Trimestriel","description":"Accès illimité","durationDays":90,"price":65000.00}
            """;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private SubscriptionPlanRepository plans;
    @Autowired
    private UserSubscriptionRepository subscriptions;
    @Autowired
    private EntityManager entityManager;
    @MockBean
    private JwtDecoder decoder;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> System.getenv("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> System.getenv("SHOP_TEST_DB_PASSWORD"));
    }

    @BeforeEach
    void configureJwtRoles() {
        when(decoder.decode("admin-token")).thenReturn(jwt("admin-token", "admin"));
        when(decoder.decode("user-token")).thenReturn(jwt("user-token", "user"));
    }

    @Test
    void anonymouslyListsOnlyActivePlansWithPublicFields() throws Exception {
        var active = savePlan();
        var unavailable = new SubscriptionPlan("Annuel", null, 365, new BigDecimal("200000.00"));
        unavailable.setActive(false);
        plans.saveAndFlush(unavailable);

        mvc.perform(get(PUBLIC)).andExpect(status().isOk()).andExpect(content().json("""
                [{"id":%d,"name":"Mensuel","description":"Accès à la salle","durationDays":30,"price":25000.00}]
                """.formatted(active.getId()), true));
    }

    @Test
    void requiresAnAdminToWritePlans() throws Exception {
        mvc.perform(post(ADMIN).contentType("application/json").content(CREATE_BODY)).andExpect(status().isUnauthorized());
        mvc.perform(asUser(post(ADMIN).contentType("application/json").content(CREATE_BODY))).andExpect(status().isForbidden());
        mvc.perform(asUser(put(ADMIN + "/1").contentType("application/json").content(CREATE_BODY))).andExpect(status().isForbidden());
        mvc.perform(asUser(patch(ADMIN + "/1/active").contentType("application/json").content("{\"active\":false}")))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsAnActivePlanAndReturnsAdminFields() throws Exception {
        mvc.perform(asAdmin(post(ADMIN).contentType("application/json").content(CREATE_BODY)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Trimestriel"))
                .andExpect(jsonPath("$.description").value("Accès illimité"))
                .andExpect(jsonPath("$.durationDays").value(90))
                .andExpect(jsonPath("$.price").value(65000.0))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.updatedAt").isString());
        assertThat(plans.findByActiveTrue()).extracting(SubscriptionPlan::getName).contains("Trimestriel");
    }

    @ParameterizedTest
    @MethodSource("invalidPlans")
    void rejectsInvalidPlanFieldsWithApiError(String field, String body) throws Exception {
        mvc.perform(asAdmin(post(ADMIN).contentType("application/json").content(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field));
    }

    private static Stream<Arguments> invalidPlans() {
        return Stream.of(
                Arguments.of("name", CREATE_BODY.replace("Trimestriel", " ")),
                Arguments.of("durationDays", CREATE_BODY.replace(":90", ":0")),
                Arguments.of("price", CREATE_BODY.replace("65000.00", "-1")),
                Arguments.of("price", CREATE_BODY.replace("65000.00", "0.001")),
                Arguments.of("price", CREATE_BODY.replace("65000.00", "10000000000.00")));
    }

    @Test
    void updatesPlanWithoutChangingExistingSubscriptionTerms() throws Exception {
        var plan = savePlan();
        var subscription = subscribe(plan);

        mvc.perform(asAdmin(put(ADMIN + "/" + plan.getId()).contentType("application/json").content(CREATE_BODY)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Trimestriel"))
                .andExpect(jsonPath("$.price").value(65000.0));

        entityManager.clear();
        var saved = subscriptions.findById(subscription.getId()).orElseThrow();
        assertThat(saved.getPlanName()).isEqualTo("Mensuel");
        assertThat(saved.getPlanPrice()).isEqualByComparingTo("25000.00");
        assertThat(saved.getPlan().getName()).isEqualTo("Trimestriel");
        assertThat(saved.getStatus()).isEqualTo(ACTIVE);
    }

    @Test
    void returnsApiErrorForAnUnknownPlan() throws Exception {
        mvc.perform(asAdmin(put(ADMIN + "/" + Long.MAX_VALUE).contentType("application/json").content(CREATE_BODY)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        mvc.perform(asAdmin(toggle(Long.MAX_VALUE, false)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void deactivatesAndReactivatesWithoutDeletingThePlanOrChangingTheSubscription() throws Exception {
        var plan = savePlan();
        var subscription = subscribe(plan);

        mvc.perform(asAdmin(toggle(plan.getId(), false))).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mvc.perform(get(PUBLIC)).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        assertThat(plans.existsById(plan.getId())).isTrue();
        assertThat(plans.findByIdAndActiveTrue(plan.getId())).isEmpty();
        entityManager.clear();
        assertThat(subscriptions.findById(subscription.getId()).orElseThrow().getStatus()).isEqualTo(ACTIVE);

        mvc.perform(asAdmin(toggle(plan.getId(), true))).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        mvc.perform(get(PUBLIC)).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(plan.getId()));
    }

    private SubscriptionPlan savePlan() {
        return plans.saveAndFlush(new SubscriptionPlan("Mensuel", "Accès à la salle", 30, new BigDecimal("25000.00")));
    }

    private UserSubscription subscribe(SubscriptionPlan plan) {
        var start = LocalDate.of(2025, 1, 15);
        return subscriptions.saveAndFlush(new UserSubscription(UUID.randomUUID(), plan, start, start.plusDays(29)));
    }

    private static Jwt jwt(String token, String role) {
        return Jwt.withTokenValue(token).header("alg", "ES256").subject("807717a4-df35-483e-b9d1-90017bb040ca")
                .claim("app_metadata", Map.of("role", role)).build();
    }

    private static MockHttpServletRequestBuilder toggle(Long id, boolean active) {
        return patch(ADMIN + "/" + id + "/active").contentType("application/json").content("{\"active\":" + active + "}");
    }

    private static MockHttpServletRequestBuilder asUser(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer user-token");
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer admin-token");
    }
}
