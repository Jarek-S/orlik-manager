package pl.net.orlik.match.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import pl.net.orlik.match.MatchView;
import pl.net.orlik.match.SignupStatus;
import pl.net.orlik.match.TeamSide;

/**
 * A match of a group as its members see it.
 *
 * @param pitchId {@code null}: the place was typed in
 * @param venue   the pitch's name or the place typed in
 * @param address the pitch's; {@code null}: not given
 * @param cancelledAt        {@code null}: not called off
 * @param cancellationReason {@code null}: not called off, or no reason given
 * @param selector           {@code null}: nobody, the owner and admins pick the teams
 * @param lineupsPublished   the whole group sees the teams
 * @param teams              both, the first one first; empty when the viewer does not see them
 * @param score   {@code null}: not typed in
 * @param goals   in the order of the match; they need not add up to the score
 * @param signups the list, then the waiting list, each in its order
 */
public record GroupMatchView(UUID id, LocalDate date, LocalTime time, Instant startsAt, UUID pitchId, String venue,
        String address, int playersPerTeam, boolean withGoalkeeper, int signupLimit, Instant signupDeadline,
        int signupsEndHoursBefore, String note, Instant cancelledAt, String cancellationReason,
        SelectorView selector, boolean lineupsPublished, List<MatchView.TeamView> teams,
        Score score, List<GoalView> goals, List<SignupView> signups) {

    /**
     * @param side   the team it counts for, also an own goal
     * @param assist {@code null}: nobody
     */
    public record GoalView(UUID id, TeamSide side, PersonView scorer, PersonView assist, boolean ownGoal) {
    }

    /** @param name {@code null}: a former player whose name has been removed */
    public record PersonView(UUID playerId, String name) {
    }

    /**
     * Who picks the teams, signed up or not.
     *
     * @param name {@code null}: a former player whose name has been removed
     * @param me   the viewer
     */
    public record SelectorView(UUID playerId, String name, boolean me) {
    }

    /**
     * @param name             {@code null}: a former player whose name has been removed
     * @param waitlistPosition 1, 2, … on the waiting list; {@code null} when confirmed
     * @param me               the viewer's own entry
     * @param team             {@code null}: in none, or the viewer does not see the teams
     */
    public record SignupView(UUID playerId, String name, SignupStatus status, Integer waitlistPosition, boolean me,
            TeamSide team) {
    }
}
