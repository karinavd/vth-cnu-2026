package ua.cdu.edu.fotius.fspm.valorant.analytics;

import io.micronaut.core.type.Argument;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.Test;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.rest.HealthController;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@MicronautTest
class HealthControllerTest {
    @Inject
    @Client("/")
    HttpClient client;

    @Test
    void testHealthyDatabaseReturns200WithoutAuthentication() {
        var response = client.toBlocking().exchange(HttpRequest.GET("/api/v1/health"),
            Argument.mapOf(String.class, String.class));

        assertEquals(HttpStatus.OK, response.getStatus());
        assertEquals(Map.of("status", "UP"), response.body());
    }

    @Test
    void testUnavailableConnectionReturns503WithoutInternalDetails() {
        // An unsupported JDBC URL fails on connection without stopping the real test database.
        var controller = new HealthController(Jdbi.create("jdbc:unavailable:health-check"));
        var response = controller.health();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatus());
        assertEquals(new HealthController.HealthResponse("DOWN"), response.body());
    }
}
