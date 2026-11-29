package pl.net.orlik.common.protection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;

class RateLimiterTests {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-01T18:00:00Z"));
    private final RateLimiter limiter = new RateLimiter(clock);
    private final RateLimit twoPerHour = new RateLimit(2, Duration.ofHours(1));

    @Test
    void allowsUpToTheLimitThenRefusesWithTheWaitingTime() {
        limiter.acquire("create", "10.0.0.1", twoPerHour);
        clock.advance(Duration.ofMinutes(15));
        limiter.acquire("create", "10.0.0.1", twoPerHour);

        DomainException refused = catchThrowableOfType(DomainException.class,
                () -> limiter.acquire("create", "10.0.0.1", twoPerHour));

        assertThat(refused.code()).isEqualTo(CommonErrorCode.TOO_MANY_REQUESTS);
        assertThat(refused.parameters()).containsEntry("minutes", 61L - 15);
    }

    @Test
    void countsEachAddressAndActionSeparately() {
        limiter.acquire("create", "10.0.0.1", twoPerHour);
        limiter.acquire("create", "10.0.0.1", twoPerHour);

        assertThatCode(() -> limiter.acquire("create", "10.0.0.2", twoPerHour)).doesNotThrowAnyException();
        assertThatCode(() -> limiter.acquire("sign-up", "10.0.0.1", twoPerHour)).doesNotThrowAnyException();
    }

    @Test
    void newWindowStartsAfterTheOldOneEnds() {
        limiter.acquire("create", "10.0.0.1", twoPerHour);
        limiter.acquire("create", "10.0.0.1", twoPerHour);
        clock.advance(Duration.ofHours(1));

        assertThatCode(() -> limiter.acquire("create", "10.0.0.1", twoPerHour)).doesNotThrowAnyException();
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
