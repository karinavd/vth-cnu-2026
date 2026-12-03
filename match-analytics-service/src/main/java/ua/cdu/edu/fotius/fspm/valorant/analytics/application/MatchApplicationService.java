package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import io.micronaut.http.client.exceptions.HttpClientResponseException;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchHistoryEntry;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchRating;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchStats;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RankCalculatorClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RosterServiceClient;

import static ua.cdu.edu.fotius.fspm.valorant.analytics.application.MatchSubmissionException.Reason.*;

@Singleton
public class MatchApplicationService {
    private static final Logger log = LoggerFactory.getLogger(MatchApplicationService.class);

    private final MatchRepository matchRepository;
    private final RankCalculatorClient rankClient;
    private final RosterServiceClient rosterClient;

    @Inject
    public MatchApplicationService(MatchRepository matchRepository, RankCalculatorClient rankClient,
                                   RosterServiceClient rosterClient) {
        this.matchRepository = matchRepository;
        this.rankClient = rankClient;
        this.rosterClient = rosterClient;
    }

    public Match submitMatch(String rosterId, String playerId, String mapName, MatchStats stats,
                             String authorization) {
        Match match = Match.create(rosterId, playerId, mapName, stats);
        verifyLockedRoster(rosterId, authorization);

        var rating = rankClient.calculateRating(new RankCalculatorClient.RankCalculationRequest(
            stats.isWin(), stats.roundMargin(), stats.kills(), stats.deaths(),
            stats.assists(), stats.combatScore(), stats.isAfk()));
        match.recordRating(new MatchRating(rating.deltaRR(), rating.tierStatus()));

        archiveRoster(rosterId, authorization);
        try {
            matchRepository.save(match);
        } catch (Exception ex) {
            // HTTP archiving is outside the SQL transaction; compensate on persistence failure.
            try {
                rosterClient.unarchiveRoster(rosterId, authorization);
            } catch (Exception compensationFailure) {
                log.warn("Could not unarchive roster {} after persistence failure", rosterId, compensationFailure);
            }
            throw new MatchSubmissionException(PERSISTENCE_FAILED, "Failed to persist match: " + ex.getMessage(), ex);
        }
        log.info("Match recorded: matchId={}, rosterId={}, deltaRR={}", match.getId(), rosterId, rating.deltaRR());
        return match;
    }

    public List<MatchHistoryEntry> getMatchHistory(String playerId) {
        return matchRepository.findByPlayerId(playerId);
    }

    private void verifyLockedRoster(String rosterId, String authorization) {
        RosterServiceClient.RosterResponse roster;
        try {
            roster = rosterClient.getRoster(rosterId, authorization);
        } catch (HttpClientResponseException ex) {
            String message = ex.getStatus().getCode() == 404
                ? "Roster not found for roster " + rosterId
                : "Could not verify roster status for roster " + rosterId + ": " + ex.getMessage();
            throw new MatchSubmissionException(INVALID_ROSTER, message, ex);
        } catch (Exception ex) {
            throw new MatchSubmissionException(INVALID_ROSTER,
                "Could not verify roster status for roster " + rosterId + ": " + ex.getMessage(), ex);
        }
        if ("ARCHIVED".equals(roster.status())) {
            throw new MatchSubmissionException(ALREADY_SUBMITTED, "Match already submitted for roster " + rosterId);
        }
        if (!"LOCKED".equals(roster.status())) {
            throw new MatchSubmissionException(INVALID_ROSTER,
                "Roster must be LOCKED before match submission (current status: " + roster.status() + ")");
        }
    }

    private void archiveRoster(String rosterId, String authorization) {
        try {
            rosterClient.archiveRoster(rosterId, authorization);
        } catch (HttpClientResponseException ex) {
            if (ex.getStatus().getCode() == 409) {
                throw new MatchSubmissionException(ALREADY_SUBMITTED, "Match already submitted for roster " + rosterId, ex);
            }
            throw new MatchSubmissionException(ARCHIVE_FAILED, "Failed to archive roster " + rosterId + ": " + ex.getMessage(), ex);
        } catch (Exception ex) {
            throw new MatchSubmissionException(ARCHIVE_FAILED, "Failed to archive roster " + rosterId + ": " + ex.getMessage(), ex);
        }
    }
}
