package pl.net.orlik.group;

import java.util.UUID;

/**
 * Somebody's own player in one of their groups.
 *
 * @param manages they run the group: its owner or an admin
 */
public record Membership(UUID groupId, String groupName, UUID playerId, boolean manages) {
}
