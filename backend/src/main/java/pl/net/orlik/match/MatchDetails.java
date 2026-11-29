package pl.net.orlik.match;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * What the organizer types in: day and hour in the platform's zone ({@code PlatformTime.ZONE}), place, number of
 * places and an optional note. Lengths and ranges are checked at the API ({@code @Valid}); the database checks
 * them again.
 */
public record MatchDetails(LocalDate date, LocalTime time, String venue, int signupLimit, String note) {
}
