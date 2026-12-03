package ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.rest;

import java.util.List;
import java.util.Optional;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Header;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.exceptions.HttpStatusException;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import io.micronaut.serde.annotation.Serdeable;
import jakarta.inject.Inject;
import ua.cdu.edu.fotius.fspm.valorant.analytics.application.MatchApplicationService;
import ua.cdu.edu.fotius.fspm.valorant.analytics.application.MatchSubmissionException;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchStats;

@Controller("/api/v1/matches")
@ExecuteOn(TaskExecutors.BLOCKING)
public class MatchController {
    private final MatchApplicationService matchService;

    @Inject
    public MatchController(MatchApplicationService matchService) {
        this.matchService = matchService;
    }

    @Serdeable public record MatchSubmissionRequest(String rosterId, String playerId, String mapName, boolean isWin, int roundMargin, int kills, int deaths, int assists, int combatScore, boolean isAfk) {}
    @Serdeable public record MatchSubmissionResponse(String matchId, int deltaRR, String tierStatus) {}
    @Serdeable public record MatchHistoryItemDto(String matchId, String mapName, String result, int deltaRR, String tierStatus) {}

    @Post("/submit")
    public MatchSubmissionResponse submitMatch(@Body MatchSubmissionRequest request,
                                               @Header("Authorization") Optional<String> authHeader) {
        String authorization = authHeader
            .filter(h -> !h.isBlank() && h.startsWith("Bearer "))
            .orElseThrow(() -> new HttpStatusException(HttpStatus.UNAUTHORIZED, "Missing or invalid Bearer token"));

        try {
            var stats = new MatchStats(request.isWin(), request.roundMargin(), request.kills(),
                request.deaths(), request.assists(), request.combatScore(), request.isAfk());
            var match = matchService.submitMatch(request.rosterId(), request.playerId(), request.mapName(), stats, authorization);
            return new MatchSubmissionResponse(match.getId(), match.getRating().deltaRR(), match.getRating().tierStatus());
        } catch (DomainException ex) {
            throw new HttpStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        } catch (MatchSubmissionException ex) {
            HttpStatus status = switch (ex.getReason()) {
                case ALREADY_SUBMITTED -> HttpStatus.CONFLICT;
                case PERSISTENCE_FAILED -> HttpStatus.INTERNAL_SERVER_ERROR;
                case INVALID_ROSTER, ARCHIVE_FAILED -> HttpStatus.BAD_REQUEST;
            };
            throw new HttpStatusException(status, ex.getMessage());
        }
    }

    @Get("/history/{playerId}")
    public HttpResponse<List<MatchHistoryItemDto>> getMatchHistory(String playerId) {
        var history = matchService.getMatchHistory(playerId).stream()
            .map(entry -> new MatchHistoryItemDto(entry.matchId(), entry.mapName(), entry.result(),
                entry.deltaRR(), entry.tierStatus()))
            .toList();
        return HttpResponse.ok(history);
    }
}
