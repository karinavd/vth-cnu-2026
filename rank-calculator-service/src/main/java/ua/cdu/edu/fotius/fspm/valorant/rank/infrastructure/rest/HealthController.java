package ua.cdu.edu.fotius.fspm.valorant.rank.infrastructure.rest;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.serde.annotation.Serdeable;

@Controller("/api/v1/health")
public class HealthController {
    @Serdeable
    public record HealthResponse(String status) {}

    @Get
    public HealthResponse health() {
        return new HealthResponse("UP");
    }
}
