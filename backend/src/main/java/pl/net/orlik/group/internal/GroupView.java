package pl.net.orlik.group.internal;

import java.time.Instant;
import java.util.UUID;
import pl.net.orlik.group.GroupRole;

/**
 * A group as the signed-in user sees it.
 *
 * @param myRole   {@code null} for a platform operator who is not a member
 * @param closedAt {@code null} for an open group
 */
public record GroupView(UUID id, String name, GroupRole myRole, Instant closedAt) {

    static GroupView of(Group group, GroupRole myRole) {
        return new GroupView(group.getId(), group.getName(), myRole, group.getClosedAt());
    }
}
