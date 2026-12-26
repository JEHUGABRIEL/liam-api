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
class PageantEditionIntegrationTest {

    private static final String CURRENT = "/api/pageant/editions/current";
    private static final String CONTESTANTS = CURRENT + "/contestants";
    private static final String PHOTO = "https://example.supabase.co/storage/v1/object/public/pageant-photos/photo.webp";
    private static final LocalDateTime SUBMISSION_TIME = LocalDateTime.of(2025, 2, 15, 10, 0);
    private static final String ADMIN = "/api/admin/pageant/editions";
    private static final String CREATE_BODY = """
            {"year":2025,"title":"Miss Centrafrique 2025","registrationDeadline":"2025-06-30"}
            """;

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
    void exposesOnlyPublicFieldsOfTheOpenEdition() throws Exception {
        var open = edition(2025, true);
        edition(2026, false);

        mvc.perform(get(CURRENT)).andExpect(status().isOk()).andExpect(content().json("""
                {"id":%d,"year":2025,"title":"Miss Centrafrique 2025",
                 "registrationDeadline":"2025-06-30","registrationOpen":true}
                """.formatted(open.getId()), true));
    }

    @Test
    void returnsTypedNotFoundWhenThereIsNoOpenEdition() throws Exception {
        edition(2025, false);
        mvc.perform(get(CURRENT)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NO_OPEN_EDITION"));
    }

    @Test
    void publishesOnlyApprovedContestantsFromTheOpenEditionInStableOrder() throws Exception {
        var current = edition(2025, true);
        var closed = edition(2024, false);
        contestant(current, 1, APPROVED, SUBMISSION_TIME.plusDays(1));
        contestant(current, 2, APPROVED, SUBMISSION_TIME);
        contestant(current, 3, APPROVED, SUBMISSION_TIME);
        contestant(current, 4, SUBMITTED, SUBMISSION_TIME);
        contestant(current, 5, SUBMITTED, SUBMISSION_TIME);
        contestant(closed, 6, APPROVED, SUBMISSION_TIME.minusDays(1));
        entityManager.clear();

        mvc.perform(get(CONTESTANTS)).andExpect(status().isOk())
                .andExpect(content().json("""
                        [
                          {"fullName":"Candidate 2","city":"Bangui","photoUrl":"%1$s","motivation":"Candidature"},
                          {"fullName":"Candidate 3","city":"Bangui","photoUrl":"%1$s","motivation":"Candidature"},
                          {"fullName":"Candidate 1","city":"Bangui","photoUrl":"%1$s","motivation":"Candidature"}
                        ]
                        """.formatted(PHOTO), true));
    }

    @Test
    void returnsNotFoundWhenThereIsNoOpenEditionEvenWithApprovedContestants() throws Exception {
        contestant(edition(2025, false), 1, APPROVED, SUBMISSION_TIME);

        mvc.perform(get(CONTESTANTS)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NO_OPEN_EDITION"));
    }

    @Test
    void returnsAnEmptyListWhenNoContestantHasBeenApproved() throws Exception {
        var current = edition(2025, true);
        contestant(current, 1, REVIEWING, SUBMISSION_TIME);
        contestant(current, 2, REJECTED, SUBMISSION_TIME);

        mvc.perform(get(CONTESTANTS)).andExpect(status().isOk())
                .andExpect(content().json("[]", true));
    }

    @Test
    void requiresAnAdminToCreateAnEdition() throws Exception {
        mvc.perform(post(ADMIN).contentType(APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(ADMIN).header(AUTHORIZATION, "Bearer user-token")
                        .contentType(APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsAClosedEditionWithAdminFields() throws Exception {
        mvc.perform(asAdmin(post(ADMIN).contentType(APPLICATION_JSON).content(CREATE_BODY)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.year").value(2025))
                .andExpect(jsonPath("$.title").value("Miss Centrafrique 2025"))
                .andExpect(jsonPath("$.registrationDeadline").value("2025-06-30"))
                .andExpect(jsonPath("$.registrationOpen").value(false))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.updatedAt").isString());
        assertThat(editions.findByYear(2025)).hasValueSatisfying(saved ->
                assertThat(saved.isRegistrationOpen()).isFalse());
    }

    @Test
    void refusesAnExistingYear() throws Exception {
        edition(2025, false);
        mvc.perform(asAdmin(post(ADMIN).contentType(APPLICATION_JSON).content(CREATE_BODY)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @ParameterizedTest
    @CsvSource({"1999, 'Titre', year", "2200, 'Titre', year", "2025, ' ', title"})
    void rejectsInvalidCreationFields(int year, String title, String field) throws Exception {
        mvc.perform(asAdmin(post(ADMIN).contentType(APPLICATION_JSON)
                        .content("{\"year\":%d,\"title\":\"%s\"}".formatted(year, title))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field));
    }

    @Test
    void paginatesOpenAndClosedEditionsByDescendingYear() throws Exception {
        edition(2025, true);
        edition(2026, false);
        mvc.perform(asAdmin(get(ADMIN))).andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].year").value(2026))
                .andExpect(jsonPath("$.content[0].registrationOpen").value(false))
                .andExpect(jsonPath("$.content[1].registrationOpen").value(true));
        mvc.perform(asAdmin(get(ADMIN).param("page", "1").param("size", "1")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].year").value(2025));
        mvc.perform(asAdmin(get(ADMIN).param("size", "101"))).andExpect(status().isBadRequest());
    }

    @Test
    void updatesTitleAndClearsDeadlineOfAnOpenEdition() throws Exception {
        var saved = edition(2025, true);
        mvc.perform(asAdmin(put(ADMIN + "/{id}", saved.getId()).contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Nouveau titre\",\"registrationDeadline\":null}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Nouveau titre"))
                .andExpect(jsonPath("$.registrationDeadline").isEmpty())
                .andExpect(jsonPath("$.registrationOpen").value(true));
    }

    @Test
    void opensAndClosesAnEditionIdempotently() throws Exception {
        var saved = edition(2025, false);
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(asAdmin(patch(ADMIN + "/{id}/open", saved.getId()))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.registrationOpen").value(true));
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(asAdmin(patch(ADMIN + "/{id}/close", saved.getId()))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.registrationOpen").value(false));
        }
        mvc.perform(get(CURRENT)).andExpect(status().isNotFound());
    }

    @Test
    void refusesToOpenAnotherEdition() throws Exception {
        var opened = edition(2025, true);
        var closed = edition(2026, false);
        mvc.perform(asAdmin(patch(ADMIN + "/{id}/open", closed.getId())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
        mvc.perform(get(CURRENT)).andExpect(jsonPath("$.id").value(opened.getId()));
    }

    @Test
    void returnsNotFoundForUpdateOpenAndCloseOnAMissingEdition() throws Exception {
        mvc.perform(asAdmin(put(ADMIN + "/{id}", Long.MAX_VALUE).contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Titre\"}")))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        mvc.perform(asAdmin(patch(ADMIN + "/{id}/open", Long.MAX_VALUE))).andExpect(status().isNotFound());
        mvc.perform(asAdmin(patch(ADMIN + "/{id}/close", Long.MAX_VALUE))).andExpect(status().isNotFound());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void allowsOnlyOneOfTwoConcurrentOpeningRequests() throws Exception {
        var first = edition(2025, false);
        var second = edition(2026, false);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstRequest = executor.submit(() -> openAtSameTime(first.getId(), ready, start));
            var secondRequest = executor.submit(() -> openAtSameTime(second.getId(), ready, start));
            assertThat(ready.await(10, SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(firstRequest.get(10, SECONDS), secondRequest.get(10, SECONDS)))
                    .containsExactlyInAnyOrder(200, 422);
            assertThat(editions.findAllById(List.of(first.getId(), second.getId())))
                    .filteredOn(PageantEdition::isRegistrationOpen).hasSize(1);
        } finally {
            editions.deleteAllByIdInBatch(List.of(first.getId(), second.getId()));
        }
    }

    private int openAtSameTime(Long id, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(10, SECONDS)) {
            throw new IllegalStateException("Concurrent opening did not start");
        }
        return mvc.perform(asAdmin(patch(ADMIN + "/{id}/open", id))).andReturn().getResponse().getStatus();
    }

    private PageantEdition edition(int year, boolean open) {
        var edition = new PageantEdition(year, "Miss Centrafrique " + year, LocalDate.of(year, 6, 30));
        edition.setRegistrationOpen(open);
        return editions.saveAndFlush(edition);
    }

    private void contestant(PageantEdition edition, int number, RegistrationStatus status, LocalDateTime createdAt) {
        var registration = new ContestantRegistration(edition, UUID.randomUUID(), "Candidate " + number,
                "candidate" + number + "@example.test", "2367512345" + number, LocalDate.of(2000, 1, 1),
                "Bangui", "Candidature", PHOTO);
        registration.setStatus(status);
        if (status == REJECTED) {
            registration.setRejectionReason("Dossier incomplet");
        }
        var saved = registrations.saveAndFlush(registration);
        entityManager.createNativeQuery("UPDATE contestant_registration SET created_at = :time WHERE id = :id")
                .setParameter("time", createdAt)
                .setParameter("id", saved.getId())
                .executeUpdate();
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer admin-token");
    }

    private static Jwt jwt(String token, String role) {
        return Jwt.withTokenValue(token)
                .header("alg", "ES256")
                .subject(UUID.randomUUID().toString())
                .claim("app_metadata", Map.of("role", role))
                .build();
    }
}
