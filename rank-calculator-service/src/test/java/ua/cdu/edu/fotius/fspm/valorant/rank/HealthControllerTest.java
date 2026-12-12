package ua.cdu.edu.fotius.fspm.valorant.rank;

import io.micronaut.core.type.Argument;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@MicronautTest
class HealthControllerTest {
    @Inject
    @Client("/")
    HttpClient client;

    @Test
    void testStatelessServiceReturns200WithoutAuthentication() {
        var response = client.toBlocking().exchange(HttpRequest.GET("/api/v1/health"),
            Argument.mapOf(String.class, String.class));

        assertEquals(HttpStatus.OK, response.getStatus());
        assertEquals(Map.of("status", "UP"), response.body());
    }
}
