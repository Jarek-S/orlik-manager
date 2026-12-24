package pl.net.orlik.group.internal;

import java.time.Instant;
import java.util.UUID;

/** Somebody who left the group or was removed from it, as those who run the group see them. */
public record FormerPlayerView(UUID id, String displayName, Integer shirtNumber, Instant leftAt) {
}
