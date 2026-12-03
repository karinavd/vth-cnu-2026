package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;

/** Immutable statistics; the limits agree with the rank-calculator contract. */
public record MatchStats(boolean isWin, int roundMargin, int kills, int deaths,
                         int assists, int combatScore, boolean isAfk) {
    public MatchStats {
        if (roundMargin < 1 || roundMargin > 13) {
            throw new DomainException("INVALID_MATCH_STATS", "roundMargin must be between 1 and 13");
        }
        if (kills < 0 || kills > 100 || assists < 0 || assists > 100) {
            throw new DomainException("INVALID_MATCH_STATS", "kills and assists must be between 0 and 100");
        }
        if (deaths < 0 || deaths > 24) {
            throw new DomainException("INVALID_MATCH_STATS", "deaths must be between 0 and 24 in a regulation match");
        }
        if (combatScore < 0 || combatScore > 1000) {
            throw new DomainException("INVALID_MATCH_STATS", "combatScore must be between 0 and 1000");
        }
    }
}
