package ua.cdu.edu.fotius.fspm.valorant.analytics.domain;

import org.junit.jupiter.api.Test;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchRating;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchStats;

import static org.junit.jupiter.api.Assertions.*;

class MatchTest {
    private static final MatchStats STATS = new MatchStats(true, 5, 22, 12, 5, 310, false);

    @Test
    void requiresRatingAndRecordsItOnlyOnce() {
        var match = Match.create("r-101", "p-001", "Ascent", STATS);
        assertEquals("MATCH_NOT_RATED", assertThrows(DomainException.class, match::getRating).getCode());

        var rating = new MatchRating(25, "PROMOTED");
        match.recordRating(rating);
        assertEquals(rating, match.getRating());
        assertEquals("MATCH_ALREADY_RATED",
            assertThrows(DomainException.class, () -> match.recordRating(new MatchRating(0, "MAINTAINED"))).getCode());
        assertEquals(rating, match.getRating());
    }

    @Test
    void rejectsMissingOrOversizedMatchDetails() {
        assertAll(
            () -> assertThrows(DomainException.class, () -> Match.create(null, "p-001", "Ascent", STATS)),
            () -> assertThrows(DomainException.class, () -> Match.create("r-101", " ", "Ascent", STATS)),
            () -> assertThrows(DomainException.class, () -> Match.create("r-101", "p-001", "", STATS)),
            () -> assertThrows(DomainException.class, () -> Match.create("r-101", "p-001", "x".repeat(31), STATS))
        );
    }

    @Test
    void rejectsStatisticsOutsideCompetitiveLimits() {
        assertAll(
            () -> assertThrows(DomainException.class, () -> new MatchStats(true, 0, 22, 12, 5, 310, false)),
            () -> assertThrows(DomainException.class, () -> new MatchStats(true, 14, 22, 12, 5, 310, false)),
            () -> assertThrows(DomainException.class, () -> new MatchStats(true, 5, -1, 12, 5, 310, false)),
            () -> assertThrows(DomainException.class, () -> new MatchStats(true, 5, 101, 12, 5, 310, false)),
            () -> assertThrows(DomainException.class, () -> new MatchStats(true, 5, 22, -1, 5, 310, false)),
            () -> assertThrows(DomainException.class, () -> new MatchStats(true, 5, 22, 25, 5, 310, false)),
            () -> assertThrows(DomainException.class, () -> new MatchStats(true, 5, 22, 12, -1, 310, false)),
            () -> assertThrows(DomainException.class, () -> new MatchStats(true, 5, 22, 12, 101, 310, false)),
            () -> assertThrows(DomainException.class, () -> new MatchStats(true, 5, 22, 12, 5, -1, false)),
            () -> assertThrows(DomainException.class, () -> new MatchStats(true, 5, 22, 12, 5, 1001, false))
        );
    }

    @Test
    void acceptsBoundaryStatisticsAndNegativeRatingDelta() {
        assertDoesNotThrow(() -> new MatchStats(false, 1, 0, 0, 0, 0, true));
        assertDoesNotThrow(() -> new MatchStats(true, 13, 100, 24, 100, 1000, false));
        assertEquals(-20, new MatchRating(-20, "DEMOTED").deltaRR());
    }

    @Test
    void rejectsMissingOrOversizedRatingStatus() {
        assertAll(
            () -> assertThrows(DomainException.class, () -> new MatchRating(25, null)),
            () -> assertThrows(DomainException.class, () -> new MatchRating(25, " ")),
            () -> assertThrows(DomainException.class, () -> new MatchRating(25, "x".repeat(21)))
        );
    }
}
