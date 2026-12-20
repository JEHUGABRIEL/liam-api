package com.liamgroupe.backend;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

@ActiveProfiles("prod")
@SpringBootTest(webEnvironment = RANDOM_PORT, properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration",
        "spring.flyway.enabled=false",
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key",
        "spring.security.user.name=health-test",
        "spring.security.user.password=health-test-password"
})
class HealthEndpointTest {

    @Autowired
    private TestRestTemplate http;

    @Test
    void exposesPublicHealthWithOnlyTheStatus() throws Exception {
        var response = http.getForEntity("/api/health", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JSONAssert.assertEquals("""
                {"status":"UP"}
                """, response.getBody(), true);
    }

    @Test
    void hidesActuatorDiscoveryAndOtherEndpointsInProduction() {
        var authenticatedHttp = http.withBasicAuth("health-test", "health-test-password");

        for (String path : new String[]{"/api", "/api/info", "/actuator", "/actuator/health",
                "/api/health/liveness", "/api/health/readiness"}) {
            var response = authenticatedHttp.getForEntity(path, String.class);

            assertThat(response.getStatusCode()).as("GET %s", path).isEqualTo(HttpStatus.NOT_FOUND);
        }
    }
}
