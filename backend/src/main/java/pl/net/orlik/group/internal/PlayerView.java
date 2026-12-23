package pl.net.orlik.group.internal;

import java.util.UUID;
import pl.net.orlik.group.GroupRole;

/** @param me the profile of the signed-in user */
public record PlayerView(UUID id, String displayName, GroupRole role, boolean me) {
}
