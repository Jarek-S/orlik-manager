package pl.net.orlik.match;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * A match as people see it: details and the active entries (withdrawn ones left out) in sign-up order.
 *
 * @param signups confirmed first, then the waiting list
 */
public record MatchView(UUID id, LocalDate date, LocalTime time, Instant startsAt, String venue, int signupLimit,
        String note, boolean signupsClosed, List<SignupView> signups) {

    /**
     * @param waitlistPosition 1, 2, … on the waiting list; {@code null} when confirmed
     * @param mine             added by the browser that asks (it may withdraw it)
     */
    public record SignupView(UUID id, String name, SignupStatus status, Integer waitlistPosition, boolean mine) {
    }
}
