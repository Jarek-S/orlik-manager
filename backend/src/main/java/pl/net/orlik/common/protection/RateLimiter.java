package pl.net.orlik.common.protection;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;

/**
 * Limits operations per client address in fixed time windows, in memory: one backend instance, and a restart
 * merely resets the counters. Addresses are not stored anywhere else. Throws {@code TOO_MANY_REQUESTS}.
 */
@Component
public class RateLimiter {

    /** Counters older than their window are dropped once the map grows past this. */
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final Clock clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** Counts the operation, or fails when the address already used up the limit of this action. */
    public void acquire(String action, String address, RateLimit limit) {
        Instant now = Instant.now(clock);
        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.values().removeIf(window -> window.endsAt().isBefore(now));
        }
        Window window = windows.compute(action + '|' + address, (key, current) ->
                current == null || !now.isBefore(current.endsAt())
                        ? new Window(now.plus(limit.window()), 1)
                        : new Window(current.endsAt(), current.count() + 1));
        if (window.count() > limit.max()) {
            long minutes = Math.max(1, Duration.between(now, window.endsAt()).toMinutes() + 1);
            throw new DomainException(CommonErrorCode.TOO_MANY_REQUESTS, Map.of("minutes", minutes));
        }
    }

    private record Window(Instant endsAt, int count) {
    }
}
