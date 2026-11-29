package pl.net.orlik.common;

import java.time.ZoneId;

/** The platform's local time: dates and times people type in (match day and hour) are in this zone. */
public final class PlatformTime {

    /** Poland; daylight saving changes come from the zone rules. */
    public static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    private PlatformTime() {
    }
}
