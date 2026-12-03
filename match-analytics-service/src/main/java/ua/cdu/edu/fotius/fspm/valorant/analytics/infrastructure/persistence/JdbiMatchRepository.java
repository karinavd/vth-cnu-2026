package ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.persistence;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.List;
import java.util.UUID;
import org.jdbi.v3.core.Jdbi;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchHistoryEntry;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;

@Singleton
public class JdbiMatchRepository implements MatchRepository {
    private final Jdbi jdbi;

    @Inject
    public JdbiMatchRepository(Jdbi jdbi) {
        this.jdbi = jdbi;
    }

    @Override
    public void save(Match match) {
        var rating = match.getRating();
        var stats = match.getStats();
        jdbi.useTransaction(handle -> {
            handle.createUpdate("""
                    INSERT INTO matches (id, roster_id, map_name, result, round_margin)
                    VALUES (:id, :rid, :map, :res, :margin)
                    """)
                .bind("id", match.getId())
                .bind("rid", match.getRosterId())
                .bind("map", match.getMapName())
                .bind("res", stats.isWin() ? "WIN" : "LOSS")
                .bind("margin", stats.roundMargin())
                .execute();

            handle.createUpdate("""
                    INSERT INTO match_players
                        (id, match_id, player_id, kills, deaths, assists, combat_score, delta_rr, tier_status)
                    VALUES (:id, :mid, :pid, :k, :d, :a, :score, :rr, :tier)
                    """)
                .bind("id", UUID.randomUUID().toString())
                .bind("mid", match.getId())
                .bind("pid", match.getPlayerId())
                .bind("k", stats.kills())
                .bind("d", stats.deaths())
                .bind("a", stats.assists())
                .bind("score", stats.combatScore())
                .bind("rr", rating.deltaRR())
                .bind("tier", rating.tierStatus())
                .execute();
        });
    }

    @Override
    public List<MatchHistoryEntry> findByPlayerId(String playerId) {
        return List.copyOf(jdbi.withHandle(handle ->
            handle.createQuery("""
                    SELECT m.id, m.map_name, m.result, mp.delta_rr, mp.tier_status
                    FROM matches m JOIN match_players mp ON m.id = mp.match_id
                    WHERE mp.player_id = :pid ORDER BY m.played_at DESC
                    """)
                .bind("pid", playerId)
                .map((rs, ctx) -> new MatchHistoryEntry(
                    rs.getString("id"), rs.getString("map_name"), rs.getString("result"),
                    rs.getInt("delta_rr"), rs.getString("tier_status")))
                .list()
        ));
    }
}
