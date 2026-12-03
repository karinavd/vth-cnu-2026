package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;

public record MatchRating(int deltaRR, String tierStatus) {
    public MatchRating {
        if (tierStatus == null || tierStatus.isBlank() || tierStatus.length() > 20) {
            throw new DomainException("INVALID_MATCH_RATING", "tierStatus must contain between 1 and 20 characters");
        }
    }
}
