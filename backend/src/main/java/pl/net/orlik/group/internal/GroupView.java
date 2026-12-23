package pl.net.orlik.group.internal;

import java.util.UUID;
import pl.net.orlik.group.GroupRole;

/**
 * A group as the signed-in user sees it.
 *
 * @param myRole {@code null} for a platform operator who is not a member
 */
public record GroupView(UUID id, String name, GroupRole myRole) {
}
