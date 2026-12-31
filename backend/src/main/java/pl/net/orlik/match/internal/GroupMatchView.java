package pl.net.orlik.match.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * A match of a group as its members see it.
 *
 * @param pitchId {@code null}: the place was typed in
 * @param venue   the pitch's name or the place typed in
 * @param address the pitch's; {@code null}: not given
 */
public record GroupMatchView(UUID id, LocalDate date, LocalTime time, Instant startsAt, UUID pitchId, String venue,
        String address, int playersPerTeam, boolean withGoalkeeper, int signupLimit, Instant signupDeadline,
        int signupsEndHoursBefore, String note) {
}
