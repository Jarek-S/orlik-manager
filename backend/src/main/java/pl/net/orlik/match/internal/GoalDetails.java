package pl.net.orlik.match.internal;

import java.util.UUID;
import pl.net.orlik.match.TeamSide;

/**
 * A goal to be recorded.
 *
 * @param side     the team it counts for, also an own goal
 * @param assistId {@code null}: nobody, always so for an own goal
 */
public record GoalDetails(TeamSide side, UUID scorerId, UUID assistId, boolean ownGoal) {
}
