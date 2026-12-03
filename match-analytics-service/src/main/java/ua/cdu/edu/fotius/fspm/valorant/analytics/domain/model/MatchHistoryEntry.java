package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

/** Read-only summary: history does not need to reconstruct the submission's inputs. */
public record MatchHistoryEntry(String matchId, String mapName, String result, int deltaRR, String tierStatus) {}
