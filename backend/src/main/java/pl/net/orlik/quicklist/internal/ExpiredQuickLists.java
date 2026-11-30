package pl.net.orlik.quicklist.internal;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Traces of expired lists ({@code quick_list_expired}): just the public token and when the list expired — a plain
 * table without an entity (its key is the token, not a UUID).
 */
@Repository
public class ExpiredQuickLists {

    private final JdbcClient jdbc;

    ExpiredQuickLists(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void add(String publicToken, Instant expiredAt) {
        jdbc.sql("INSERT INTO quick_list_expired (public_token, expired_at) VALUES (?, ?)")
                .params(publicToken, expiredAt.atOffset(ZoneOffset.UTC))
                .update();
    }

    /** @return how many traces were deleted */
    public int deleteExpiredBefore(Instant cutoff) {
        return jdbc.sql("DELETE FROM quick_list_expired WHERE expired_at < ?")
                .param(cutoff.atOffset(ZoneOffset.UTC))
                .update();
    }

    public Optional<Instant> expiredAt(String publicToken) {
        return jdbc.sql("SELECT expired_at FROM quick_list_expired WHERE public_token = ?")
                .param(publicToken)
                .query(OffsetDateTime.class)
                .optional()
                .map(OffsetDateTime::toInstant);
    }
}
