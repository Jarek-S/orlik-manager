package pl.net.orlik.group;

import java.util.UUID;

/** A player's profile as other modules see it. */
public record PlayerProfile(UUID groupId, String groupName, String displayName) {
}
