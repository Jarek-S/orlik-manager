package pl.net.orlik.match.internal;

import java.util.List;

/**
 * A group's matches.
 *
 * @param upcoming the nearest first; one that has just started is still here
 * @param past     the latest first, not all of them
 */
public record GroupMatchList(List<GroupMatchView> upcoming, List<GroupMatchView> past) {
}
