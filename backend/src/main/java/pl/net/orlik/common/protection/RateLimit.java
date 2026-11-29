package pl.net.orlik.common.protection;

import java.time.Duration;

/** At most {@code max} operations per {@code window} from one address. */
public record RateLimit(int max, Duration window) {

    public RateLimit {
        if (max < 1 || window.isNegative() || window.isZero()) {
            throw new IllegalArgumentException("A rate limit needs max >= 1 and a positive window");
        }
    }
}
