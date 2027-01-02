package pl.net.orlik.match.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import pl.net.orlik.group.PlayerHistory;

/** A player's history: the matches that have started with them on the list, as admins corrected it. */
@Component
class PlayedMatches implements PlayerHistory {

    private final MatchRepository matches;
    private final Clock clock;

    PlayedMatches(MatchRepository matches, Clock clock) {
        this.matches = matches;
        this.clock = clock;
    }

    @Override
    public boolean existsFor(UUID playerId) {
        return matches.existsPlayedBy(playerId, Instant.now(clock));
    }
}
