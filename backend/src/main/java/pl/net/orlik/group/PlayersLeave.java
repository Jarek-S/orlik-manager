package pl.net.orlik.group;

import java.util.List;
import java.util.UUID;

/**
 * These players are about to leave their groups (on their own, removed, or with their account). Published within the
 * leaving transaction, with their rows locked and before anything about them changes: what they are signed up for or
 * invited to is to be cancelled at once.
 */
public record PlayersLeave(List<UUID> playerIds) {
}
