package pl.net.orlik.match.internal;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * What the owner or an admin decides about a match of their group; lengths and ranges are checked at the API.
 *
 * @param pitchId               one of the group's pitches; {@code null}: {@code venue} says where
 * @param venue                 typed in; {@code null} with a pitch
 * @param playersPerTeam        with the goalkeeper, if they play with one
 * @param signupsEndHoursBefore 0: members sign up until the kick-off
 */
public record GroupMatchDetails(LocalDate date, LocalTime time, UUID pitchId, String venue, int playersPerTeam,
        boolean withGoalkeeper, int signupLimit, int signupsEndHoursBefore, String note) {
}
