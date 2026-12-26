package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.entity.ContestantRegistration;
import com.liamgroupe.backend.pageant.entity.PageantEdition;
import com.liamgroupe.backend.pageant.entity.RegistrationStatus;
import com.liamgroupe.backend.pageant.repository.ContestantRegistrationRepository;
import com.liamgroupe.backend.pageant.repository.PageantEditionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.APPROVED;
import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.REJECTED;
import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.REVIEWING;
import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.SUBMITTED;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
class ContestantRegistrationAdminIntegrationTest {

    private static final String ADMIN = "/api/admin/pageant/registrations";
    private static final String MOTIF = "Le dossier est incomplet";
    private static final UUID USER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final LocalDateTime OLD_TIMESTAMP = LocalDateTime.of(2025, 1, 15, 10, 0);

    @Autowired
    private MockMvc mvc;
    @Autowired
    private PageantEditionRepository editions;
    @Autowired
    private ContestantRegistrationRepository registrations;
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
    void requiresAuthenticationAndAdminRoleToListRegistrations() throws Exception {
        mvc.perform(get(ADMIN)).andExpect(status().isUnauthorized());
        mvc.perform(get(ADMIN).header(AUTHORIZATION, "Bearer user-token")).andExpect(status().isForbidden());
    }

    @Test
    void filtersAndPaginatesRegistrations() throws Exception {
        var first = edition(2025);
        var second = edition(2026);
        var submitted = registration(first, "23675123451", SUBMITTED);
        var approved = registration(first, "23675123452", APPROVED);
        var otherEdition = registration(second, "23675123453", APPROVED);

        mvc.perform(asAdmin(get(ADMIN))).andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].id").value(otherEdition.getId()));
        mvc.perform(asAdmin(get(ADMIN).param("page", "1").param("size", "1")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(approved.getId()));
        mvc.perform(asAdmin(get(ADMIN).param("editionId", first.getId().toString())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(asAdmin(get(ADMIN).param("status", "SUBMITTED"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(submitted.getId()));
        mvc.perform(asAdmin(get(ADMIN).param("editionId", first.getId().toString()).param("status", "APPROVED")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(approved.getId()));
        mvc.perform(asAdmin(get(ADMIN).param("size", "101"))).andExpect(status().isBadRequest());
    }

    @Test
    void returnsTheFullAdminDetailAndReportsMissingRegistrations() throws Exception {
        var edition = edition(2025);
        var saved = registration(edition, "23675123451", SUBMITTED);
        mvc.perform(asAdmin(get(ADMIN + "/{id}", saved.getId()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saved.getId()))
                .andExpect(jsonPath("$.editionId").value(edition.getId()))
                .andExpect(jsonPath("$.userId").value(USER_ID.toString()))
                .andExpect(jsonPath("$.fullName").value("Aminata Ngbale"))
                .andExpect(jsonPath("$.email").value("aminata+23675123451@example.test"))
                .andExpect(jsonPath("$.phone").value("23675123451"))
                .andExpect(jsonPath("$.birthDate").value("1998-05-12"))
                .andExpect(jsonPath("$.city").value("Bangui"))
                .andExpect(jsonPath("$.motivation").value("Représenter la jeunesse"))
                .andExpect(jsonPath("$.photoUrl").value("https://example.supabase.co/photo.jpg"))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.rejectionReason").isEmpty())
                .andExpect(jsonPath("$.createdAt").isString());
        mvc.perform(asAdmin(get(ADMIN + "/{id}", Long.MAX_VALUE))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @ParameterizedTest
    @CsvSource({"SUBMITTED, REVIEWING", "SUBMITTED, REJECTED", "REVIEWING, APPROVED", "REVIEWING, REJECTED"})
    void appliesValidTransitionsAndRefreshesTheTimestamp(RegistrationStatus from, RegistrationStatus to) throws Exception {
        var saved = registration(edition(2025), "23675123451", from);
        entityManager.createNativeQuery("UPDATE contestant_registration SET updated_at = :time WHERE id = :id")
                .setParameter("time", OLD_TIMESTAMP).setParameter("id", saved.getId()).executeUpdate();
        entityManager.clear();

        String reason = to == REJECTED ? "  " + MOTIF + "  " : null;
        mvc.perform(asAdmin(update(saved.getId(), to, reason))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(to.name()));
        entityManager.clear();
        var persisted = registrations.findById(saved.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(to);
        assertThat(persisted.getRejectionReason()).isEqualTo(to == REJECTED ? MOTIF : null);
        assertThat(persisted.getUpdatedAt()).isAfter(OLD_TIMESTAMP);
    }

    @ParameterizedTest
    @CsvSource({"APPROVED, REJECTED", "REJECTED, APPROVED"})
    void refusesToChangeFinalDecisions(RegistrationStatus from, RegistrationStatus to) throws Exception {
        var saved = registration(edition(2025), "23675123451", from);
        mvc.perform(asAdmin(update(saved.getId(), to, to == REJECTED ? MOTIF : null)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
    }

    @Test
    void validatesTheRejectionReasonAndItsLength() throws Exception {
        var saved = registration(edition(2025), "23675123451", REVIEWING);
        for (String reason : new String[]{null, "  Trop bref  ", "x".repeat(501)}) {
            mvc.perform(asAdmin(update(saved.getId(), REJECTED, reason))).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        mvc.perform(asAdmin(update(saved.getId(), APPROVED, ""))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void protectsStatusChangesAndReportsMissingRegistrations() throws Exception {
        var saved = registration(edition(2025), "23675123451", SUBMITTED);
        mvc.perform(update(saved.getId(), REVIEWING, null).header(AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden());
        mvc.perform(asAdmin(update(Long.MAX_VALUE, REVIEWING, null))).andExpect(status().isNotFound());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void letsOnlyOneConcurrentAdminTakeAFinalDecision() throws Exception {
        var edition = edition(2025);
        var saved = registration(edition, "23675123451", REVIEWING);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var approve = executor.submit(() -> decide(saved.getId(), APPROVED, null, ready, start));
            var reject = executor.submit(() -> decide(saved.getId(), REJECTED, MOTIF, ready, start));
            assertThat(ready.await(10, SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(approve.get(10, SECONDS), reject.get(10, SECONDS)))
                    .containsExactlyInAnyOrder(200, 422);
            var persisted = registrations.findById(saved.getId()).orElseThrow();
            assertThat(persisted.getStatus()).isIn(APPROVED, REJECTED);
            assertThat(persisted.getRejectionReason()).isEqualTo(persisted.getStatus() == REJECTED ? MOTIF : null);
        } finally {
            registrations.deleteById(saved.getId());
            editions.deleteById(edition.getId());
        }
    }

    private int decide(Long id, RegistrationStatus target, String reason, CountDownLatch ready, CountDownLatch start)
            throws Exception {
        ready.countDown();
        if (!start.await(10, SECONDS)) {
            throw new IllegalStateException("Concurrent review did not start");
        }
        return mvc.perform(asAdmin(update(id, target, reason))).andReturn().getResponse().getStatus();
    }

    private PageantEdition edition(int year) {
        return editions.saveAndFlush(new PageantEdition(year, "Miss Centrafrique " + year, null));
    }

    private ContestantRegistration registration(PageantEdition edition, String phone, RegistrationStatus state) {
        var registration = new ContestantRegistration(edition, USER_ID, "Aminata Ngbale",
                "aminata+" + phone + "@example.test",
                phone, LocalDate.of(1998, 5, 12), "Bangui", "Représenter la jeunesse",
                "https://example.supabase.co/photo.jpg");
        registration.setStatus(state);
        if (state == REJECTED) {
            registration.setRejectionReason("Dossier déjà rejeté");
        }
        return registrations.saveAndFlush(registration);
    }

    private static MockHttpServletRequestBuilder update(Long id, RegistrationStatus to, String reason) {
        String body = reason == null ? "{\"status\":\"%s\"}".formatted(to)
                : "{\"status\":\"%s\",\"rejectionReason\":\"%s\"}".formatted(to, reason);
        return patch(ADMIN + "/{id}/status", id).contentType(APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer admin-token");
    }

    private static Jwt jwt(String token, String role) {
        return Jwt.withTokenValue(token).header("alg", "ES256").subject(USER_ID.toString())
                .claim("app_metadata", Map.of("role", role)).build();
    }
}
