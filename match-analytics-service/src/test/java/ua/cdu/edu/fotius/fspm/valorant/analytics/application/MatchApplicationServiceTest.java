package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchStats;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RankCalculatorClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RosterServiceClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MatchApplicationServiceTest {
    private static final String AUTHORIZATION = "Bearer test-token";
    private static final MatchStats STATS = new MatchStats(true, 5, 22, 12, 5, 310, false);
    private MatchRepository repository;
    private RankCalculatorClient rankClient;
    private RosterServiceClient rosterClient;
    private MatchApplicationService service;

    @BeforeEach
    void setUp() {
        repository = mock(MatchRepository.class);
        rankClient = mock(RankCalculatorClient.class);
        rosterClient = mock(RosterServiceClient.class);
        service = new MatchApplicationService(repository, rankClient, rosterClient);
        when(rosterClient.getRoster("r-101", AUTHORIZATION))
            .thenReturn(new RosterServiceClient.RosterResponse("r-101", "p-001", "Ascent", "LOCKED", null, null));
        when(rankClient.calculateRating(any()))
            .thenReturn(new RankCalculatorClient.RankCalculationResponse(25, "PROMOTED"));
    }

    @Test
    void calculatesRatingAndArchivesBeforeSaving() {
        var match = service.submitMatch("r-101", "p-001", "Ascent", STATS, AUTHORIZATION);

        var order = inOrder(rosterClient, rankClient, repository);
        order.verify(rosterClient).getRoster("r-101", AUTHORIZATION);
        order.verify(rankClient).calculateRating(new RankCalculatorClient.RankCalculationRequest(true, 5, 22, 12, 5, 310, false));
        order.verify(rosterClient).archiveRoster("r-101", AUTHORIZATION);
        order.verify(repository).save(match);
        verify(rosterClient, never()).unarchiveRoster(any(), any());
        assertEquals(25, match.getRating().deltaRR());
    }

    @Test
    void compensatesArchivingWhenPersistenceFails() {
        var databaseFailure = new IllegalStateException("database unavailable");
        doThrow(databaseFailure).when(repository).save(any(Match.class));

        var failure = assertThrows(MatchSubmissionException.class,
            () -> service.submitMatch("r-101", "p-001", "Ascent", STATS, AUTHORIZATION));

        assertEquals(MatchSubmissionException.Reason.PERSISTENCE_FAILED, failure.getReason());
        assertSame(databaseFailure, failure.getCause());
        var order = inOrder(rosterClient, repository);
        order.verify(rosterClient).archiveRoster("r-101", AUTHORIZATION);
        order.verify(repository).save(any(Match.class));
        order.verify(rosterClient).unarchiveRoster("r-101", AUTHORIZATION);
    }

    @Test
    void preservesPersistenceFailureWhenCompensationAlsoFails() {
        var databaseFailure = new IllegalStateException("database unavailable");
        doThrow(databaseFailure).when(repository).save(any(Match.class));
        doThrow(new IllegalStateException("roster unavailable"))
            .when(rosterClient).unarchiveRoster("r-101", AUTHORIZATION);

        var failure = assertThrows(MatchSubmissionException.class,
            () -> service.submitMatch("r-101", "p-001", "Ascent", STATS, AUTHORIZATION));

        assertEquals(MatchSubmissionException.Reason.PERSISTENCE_FAILED, failure.getReason());
        assertSame(databaseFailure, failure.getCause());
    }

    @Test
    void doesNotArchiveOrSaveWhenRatingCalculationFails() {
        when(rankClient.calculateRating(any())).thenThrow(new IllegalStateException("rank unavailable"));

        assertThrows(IllegalStateException.class,
            () -> service.submitMatch("r-101", "p-001", "Ascent", STATS, AUTHORIZATION));

        verify(rosterClient, never()).archiveRoster(any(), any());
        verifyNoInteractions(repository);
    }
}
