package pl.net.orlik.quicklist.internal;

import java.time.Instant;
import java.time.OffsetDateTime;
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

    public Optional<Instant> expiredAt(String publicToken) {
        return jdbc.sql("SELECT expired_at FROM quick_list_expired WHERE public_token = ?")
                .param(publicToken)
                .query(OffsetDateTime.class)
                .optional()
                .map(OffsetDateTime::toInstant);
    }
}
