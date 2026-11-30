package pl.net.orlik.quicklist.internal;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import pl.net.orlik.common.protection.RateLimit;

/**
 * {@code orlik.quick-list}: how many lists and entries one address may create (in memory, per backend instance), and
 * the background jobs' times.
 *
 * @param createLimit         creating lists
 * @param signUpLimit         signing up (one person often adds friends: up to 3 per list)
 * @param moveOnAfter         how long after the kick-off the match counts as played and a weekly list moves on to the
 *                            next week
 * @param keepAfterLastMatch  a list that does not repeat expires this long after the kick-off of its last date
 * @param maxEmptyDates       a weekly list expires after this many dates in a row without sign-ups
 * @param keepExpiredTraces   how long an expired list's link keeps saying "expired" (then the trace is deleted)
 */
@ConfigurationProperties("orlik.quick-list")
public record QuickListProperties(RateLimit createLimit, RateLimit signUpLimit, Duration moveOnAfter,
        Duration keepAfterLastMatch, int maxEmptyDates, Duration keepExpiredTraces) {
}
