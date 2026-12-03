package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import java.util.Objects;
import java.util.UUID;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;

/** Aggregate root: a player's match submission and its calculated rating. */
public final class Match {
    private final String id;
    private final String rosterId;
    private final String playerId;
    private final String mapName;
    private final MatchStats stats;
    private MatchRating rating;

    private Match(String id, String rosterId, String playerId, String mapName,
                  MatchStats stats, MatchRating rating) {
        this.id = requiredText(id, "id", 36);
        this.rosterId = requiredText(rosterId, "rosterId", 36);
        this.playerId = requiredText(playerId, "playerId", 36);
        this.mapName = requiredText(mapName, "mapName", 30);
        this.stats = Objects.requireNonNull(stats, "stats cannot be null");
        this.rating = rating;
    }

    public static Match create(String rosterId, String playerId, String mapName, MatchStats stats) {
        return new Match(UUID.randomUUID().toString(), rosterId, playerId, mapName, stats, null);
    }

    public void recordRating(MatchRating rating) {
        if (this.rating != null) {
            throw new DomainException("MATCH_ALREADY_RATED", "Match rating has already been recorded");
        }
        this.rating = Objects.requireNonNull(rating, "rating cannot be null");
    }

    public MatchRating getRating() {
        if (rating == null) {
            throw new DomainException("MATCH_NOT_RATED", "Match must have a calculated rating before persistence");
        }
        return rating;
    }

    private static String requiredText(String value, String field, int maxLength) {
        if (value == null || value.isBlank() || value.length() > maxLength) {
            throw new DomainException("INVALID_MATCH", field + " must contain between 1 and " + maxLength + " characters");
        }
        return value;
    }

    public String getId() { return id; }
    public String getRosterId() { return rosterId; }
    public String getPlayerId() { return playerId; }
    public String getMapName() { return mapName; }
    public MatchStats getStats() { return stats; }
}
