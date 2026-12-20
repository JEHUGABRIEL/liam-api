package com.liamgroupe.backend.shared.exception;

import com.liamgroupe.backend.shared.config.TraceIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private MockMvc mvc;

    @BeforeEach
    void configureMvc() {
        mvc = MockMvcBuilders.standaloneSetup(new ErrorController())
                .setControllerAdvice(new GlobalExceptionHandler(new ApiErrorFactory()))
                .addFilters(new TraceIdFilter())
                .build();
    }

    @ParameterizedTest
    @CsvSource({
            "missing,404,RESOURCE_NOT_FOUND",
            "rule,422,BUSINESS_RULE_VIOLATION",
            "invalid,400,VALIDATION_ERROR",
            "conflict,409,CONFLICT",
            "denied,403,ACCESS_DENIED",
            "auth,401,AUTHENTICATION_REQUIRED",
            "unexpected,500,INTERNAL_SERVER_ERROR"
    })
    void mapsEachExceptionToTheSharedContract(String action, int statusCode, String errorCode) throws Exception {
        String path = "/test-errors/" + action;
        mvc.perform(get(path))
                .andExpect(status().is(statusCode))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(statusCode))
                .andExpect(jsonPath("$.code").value(errorCode))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist())
                .andExpect(jsonPath("$.traceId").doesNotExist());
    }

    @Test
    void returnsValidationFieldsAndClearsTheRequestTraceContext() throws Exception {
        mvc.perform(post("/test-errors").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("Nom requis"));
        assertThat(MDC.get("traceId")).isNull();
    }

    @Test
    void preservesTheBearerChallengeAndHidesInternalExceptionDetails() throws Exception {
        mvc.perform(get("/test-errors/auth"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        mvc.perform(get("/test-errors/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Une erreur interne est survenue."))
                .andExpect(jsonPath("$.stackTrace").doesNotExist());
    }

    @RestController
    static class ErrorController {

        @GetMapping("/test-errors/{action}")
        String throwError(@PathVariable String action) {
            throw switch (action) {
                case "missing" -> new ResourceNotFoundException("Commande introuvable");
                case "rule" -> new BusinessRuleException("Commande expirée");
                case "invalid" -> new ValidationException("Champ invalide");
                case "conflict" -> new ConflictException("Commande existante");
                case "denied" -> new AccessDeniedException("Rôle indisponible");
                case "auth" -> new AuthenticationCredentialsNotFoundException("Jeton absent");
                default -> new IllegalStateException("Détail technique");
            };
        }

        @PostMapping("/test-errors")
        String validate(@Valid @RequestBody TestRequest request) {
            return request.name();
        }

        record TestRequest(@NotBlank(message = "Nom requis") String name) {
        }
    }
}
