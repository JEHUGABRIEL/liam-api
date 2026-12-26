package com.liamgroupe.backend.pageant;

import com.jayway.jsonpath.JsonPath;
import com.liamgroupe.backend.pageant.entity.ContestantRegistration;
import com.liamgroupe.backend.pageant.entity.PageantEdition;
import com.liamgroupe.backend.pageant.repository.ContestantRegistrationRepository;
import com.liamgroupe.backend.pageant.repository.PageantEditionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.SUBMITTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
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
@Transactional
class ContestantRegistrationIntegrationTest {

    private static final String REGISTER = "/api/pageant/register";
    private static final String PHOTO = "https://example.supabase.co/storage/v1/object/public/pageant-photos/photo%20test.webp";
    private static final String BODY = """
            {"fullName":"Aminata Ngbale","email":" Aminata@Example.Test ","phone":"+236 75 12 34 56",
             "birthDate":"1998-05-12","city":"Bangui","motivation":"Candidature","photoUrl":"%s",
             "userId":"9fc85810-6eb7-4907-934d-f8eba8a30f00"}
            """.formatted(PHOTO);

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

    @Test
    void allowsAnAnonymousRegistrationAndKeepsThePhotoUrl() throws Exception {
        var edition = edition(true, null);
        var saved = register(request(BODY));

        assertThat(saved.getEdition().getId()).isEqualTo(edition.getId());
        assertThat(saved.getUserId()).isNull();
        assertThat(saved.getStatus()).isEqualTo(SUBMITTED);
        assertThat(saved.getEmail()).isEqualTo("aminata@example.test");
        assertThat(saved.getPhone()).isEqualTo("23675123456");
        assertThat(saved.getPhotoUrl()).isEqualTo(PHOTO);
    }

    @Test
    void takesTheUserIdOnlyFromTheVerifiedJwt() throws Exception {
        edition(true, null);
        var candidate = UUID.randomUUID();
        when(decoder.decode("valid-token")).thenReturn(Jwt.withTokenValue("valid-token")
                .header("alg", "ES256").subject(candidate.toString()).build());

        assertThat(register(request(BODY).header(AUTHORIZATION, "Bearer valid-token")).getUserId())
                .isEqualTo(candidate);
    }

    @Test
    void rejectsAnInvalidTokenRatherThanRegisteringTheCallerAnonymously() throws Exception {
        edition(true, null);
        when(decoder.decode("invalid-token")).thenThrow(new BadJwtException("Invalid token"));

        mvc.perform(request(BODY).header(AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        assertThat(registrations.count()).isZero();
    }

    @Test
    void refusesRegistrationWhenTheEditionIsClosed() throws Exception {
        edition(false, null);
        mvc.perform(request(BODY)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.message").value("Les inscriptions sont fermées"));
    }

    @Test
    void refusesRegistrationAfterTheDeadline() throws Exception {
        edition(true, today().minusDays(1));
        mvc.perform(request(BODY)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.message").value("La date limite d'inscription est dépassée"));
    }

    @Test
    void acceptsRegistrationOnTheDeadline() throws Exception {
        edition(true, today());
        mvc.perform(request(BODY)).andExpect(status().isCreated());
    }

    @Test
    void refusesAChildAndAFutureBirthDate() throws Exception {
        edition(true, null);
        mvc.perform(request(BODY.replace("1998-05-12", today().minusYears(17).toString())))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(request(BODY.replace("1998-05-12", today().plusDays(1).toString())))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @ParameterizedTest
    @CsvSource({
            "+23675123456, other@example.test, Une inscription existe déjà pour ce numéro de téléphone",
            "+23675123457, Aminata@Example.Test, Une inscription existe déjà pour cet email"
    })
    void detectsNormalizedDuplicateContacts(String phone, String email, String message) throws Exception {
        edition(true, null);
        register(request(BODY));

        mvc.perform(request(BODY.replace("+236 75 12 34 56", phone).replace(" Aminata@Example.Test ", email)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void validatesRequiredContactAndOptionalEmailAndPhoto() throws Exception {
        edition(true, null);
        mvc.perform(request(BODY.replace("+236 75 12 34 56", ""))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(request(BODY.replace(" Aminata@Example.Test ", "invalid"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        mvc.perform(request(BODY.replace(PHOTO, "https://other.example/portrait.jpg")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    private ContestantRegistration register(MockHttpServletRequestBuilder request) throws Exception {
        String body = mvc.perform(request).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED")).andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(body, "$.registrationId");
        entityManager.clear();
        return registrations.findById(id.longValue()).orElseThrow();
    }

    private PageantEdition edition(boolean open, LocalDate deadline) {
        var edition = new PageantEdition(2025, "Miss Centrafrique 2025", deadline);
        edition.setRegistrationOpen(open);
        return editions.saveAndFlush(edition);
    }

    private static MockHttpServletRequestBuilder request(String body) {
        return post(REGISTER).contentType(APPLICATION_JSON).content(body);
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Africa/Bangui"));
    }
}
