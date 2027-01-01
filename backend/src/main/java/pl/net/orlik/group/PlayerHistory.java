package pl.net.orlik.group;

import java.util.UUID;

/** Implemented by modules that keep what a player did: with any history, their profile is never deleted. */
public interface PlayerHistory {

    /** Asked with the player's row locked. */
    boolean existsFor(UUID playerId);
}
