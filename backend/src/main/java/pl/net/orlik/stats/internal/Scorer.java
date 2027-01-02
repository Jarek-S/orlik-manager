package pl.net.orlik.stats.internal;

import java.util.UUID;

/**
 * A player's line in the table.
 *
 * @param place shared by those with the same goals and assists
 * @param name  {@code null} when it has been removed
 * @param me    the player is the signed-in user
 */
public record Scorer(int place, UUID playerId, String name, boolean me, int matches, int goals, int assists) {
}
