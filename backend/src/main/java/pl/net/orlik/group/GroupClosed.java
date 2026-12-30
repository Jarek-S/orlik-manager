package pl.net.orlik.group;

import java.util.List;
import java.util.UUID;

/**
 * The owner has closed the group. Published within the closing transaction, with the group's row locked: whatever
 * waits for somebody to join is to be cancelled at once.
 *
 * @param playersWithoutAccount those who may have been invited
 */
public record GroupClosed(UUID groupId, List<UUID> playersWithoutAccount) {
}
