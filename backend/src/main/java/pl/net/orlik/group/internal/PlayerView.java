package pl.net.orlik.group.internal;

import java.util.UUID;
import pl.net.orlik.group.GroupRole;

/**
 * @param shirtNumber {@code null}: no usual number
 * @param me          the profile of the signed-in user
 * @param hasAccount  {@code false}: a managed player, whose profile the admins run
 * @param details     {@code null}: the signed-in user may not see them
 */
public record PlayerView(UUID id, String displayName, Integer shirtNumber, GroupRole role, boolean me,
                         boolean hasAccount, PlayerDetailsView details) {
}
