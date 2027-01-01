package pl.net.orlik.match.internal;

import java.util.UUID;

/** A match with the group it belongs to, where matches of many groups are together. */
public record NearestMatch(UUID groupId, String groupName, GroupMatchView match) {
}
