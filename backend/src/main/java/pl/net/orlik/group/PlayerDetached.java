package pl.net.orlik.group;

import java.util.UUID;

/**
 * The player stays in the group but no longer has an account: whatever needs one is to be taken from them at once.
 * Published within the detaching transaction, with the player's row locked.
 */
public record PlayerDetached(UUID playerId) {
}
