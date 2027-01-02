package pl.net.orlik.stats.internal;

import java.util.List;

/** @param matches how many matches the group has played */
public record ScorersTable(int matches, List<Scorer> players) {
}
