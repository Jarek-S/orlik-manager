package pl.net.orlik.match.internal;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Map;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.match.MatchErrorCode;

/** The moment a match starts, from the day and hour people type in (Polish time). */
public final class KickOff {

    /** A match can be planned at most this far ahead. */
    static final int MAX_DAYS_AHEAD = 366;

    private KickOff() {
    }

    static Instant at(LocalDate date, LocalTime time) {
        return ZonedDateTime.of(date, time, PlatformTime.ZONE).toInstant();
    }

    /** {@code MATCH_DATE_OUT_OF_RANGE} for a past or too distant one. */
    public static void requireInRange(LocalDate date, LocalTime time, Instant now) {
        Instant startsAt = at(date, time);
        if (!startsAt.isAfter(now) || startsAt.isAfter(now.plus(Duration.ofDays(MAX_DAYS_AHEAD)))) {
            throw new DomainException(MatchErrorCode.MATCH_DATE_OUT_OF_RANGE, Map.of("maxDays", MAX_DAYS_AHEAD));
        }
    }
}
