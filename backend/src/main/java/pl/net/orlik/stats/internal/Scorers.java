package pl.net.orlik.stats.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.group.GroupAccess;

/** Who has scored and assisted in a group; every member sees it. */
@Service
@Transactional(readOnly = true)
public class Scorers {

    private final JdbcClient jdbc;
    private final GroupAccess access;
    private final Clock clock;

    Scorers(JdbcClient jdbc, GroupAccess access, Clock clock) {
        this.jdbc = jdbc;
        this.access = access;
        this.clock = clock;
    }

    /**
     * Everybody who has played, also those who left the group. A match counts from its kick-off unless called off, for
     * those on its list (not the waiting list); own goals do not count.
     */
    public ScorersTable inGroup(UUID groupId, CurrentAccount account) {
        access.requireView(groupId, account);
        OffsetDateTime now = Instant.now(clock).atOffset(ZoneOffset.UTC);
        int matches = jdbc.sql("""
                        SELECT count(*) FROM match
                        WHERE group_id = :group AND status <> 'CANCELLED' AND starts_at <= :now""")
                .param("group", groupId).param("now", now).query(Integer.class).single();
        return new ScorersTable(matches, jdbc.sql("""
                        WITH played AS (
                            SELECT id FROM match
                            WHERE group_id = :group AND status <> 'CANCELLED' AND starts_at <= :now
                        ), appearances AS (
                            SELECT s.player_id, count(*) AS matches
                            FROM signup s JOIN played m ON m.id = s.match_id
                            WHERE s.status = 'CONFIRMED'
                            GROUP BY s.player_id
                        ), goals AS (
                            SELECT e.player_id, count(*) AS goals
                            FROM match_event e JOIN played m ON m.id = e.match_id
                            WHERE e.type = 'GOAL' AND NOT e.own_goal
                            GROUP BY e.player_id
                        ), assists AS (
                            SELECT e.assist_player_id AS player_id, count(*) AS assists
                            FROM match_event e JOIN played m ON m.id = e.match_id
                            WHERE e.type = 'GOAL' AND e.assist_player_id IS NOT NULL
                            GROUP BY e.assist_player_id
                        )
                        SELECT rank() OVER (ORDER BY coalesce(g.goals, 0) DESC, coalesce(a.assists, 0) DESC) AS place,
                               p.id AS player_id, p.display_name AS name,
                               coalesce(p.account_id = :account, FALSE) AS me,
                               ap.matches, coalesce(g.goals, 0) AS goals, coalesce(a.assists, 0) AS assists
                        FROM appearances ap
                        JOIN player p ON p.id = ap.player_id
                        LEFT JOIN goals g ON g.player_id = p.id
                        LEFT JOIN assists a ON a.player_id = p.id
                        ORDER BY place, ap.matches, p.joined_at, p.id""")
                .param("group", groupId).param("now", now).param("account", account.id())
                .query(Scorer.class).list());
    }
}
