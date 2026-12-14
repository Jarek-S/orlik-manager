package pl.net.orlik.match;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * A match as people see it: details, the active entries (withdrawn ones left out) in sign-up order, and the teams.
 *
 * @param played           the match is over (a while after kick-off, marked by the quick list's job)
 * @param lineupsPublished the organizer has shown the teams to the players
 * @param teams            both teams, the first one first; empty in {@link #withoutLineups()}
 * @param signups          confirmed first, then the waiting list
 * @param viewerSelects    the browser that asks may pick the teams for the person chosen to (the selector)
 */
public record MatchView(UUID id, LocalDate date, LocalTime time, Instant startsAt, String venue, int signupLimit,
        String note, boolean signupsClosed, boolean played, boolean lineupsPublished, List<TeamView> teams,
        List<SignupView> signups, boolean viewerSelects) {

    /** The same match without the teams and who plays in which — for players before the teams are published. */
    public MatchView withoutLineups() {
        return new MatchView(id, date, time, startsAt, venue, signupLimit, note, signupsClosed, played,
                lineupsPublished, List.of(), signups.stream().map(SignupView::withoutTeam).toList(), viewerSelects);
    }

    /** @param name {@code null}: the default name in the page's language */
    public record TeamView(TeamSide side, String name) {
    }

    /**
     * @param waitlistPosition 1, 2, … on the waiting list; {@code null} when confirmed
     * @param mine             added by the browser that asks (it may withdraw it)
     * @param team             the team the person plays in; {@code null} when in none
     * @param selector         the person picks the teams (chosen by the organizer)
     */
    public record SignupView(UUID id, String name, SignupStatus status, Integer waitlistPosition, boolean mine,
            TeamSide team, boolean selector) {

        SignupView withoutTeam() {
            return new SignupView(id, name, status, waitlistPosition, mine, null, selector);
        }
    }
}
