package pl.net.orlik.match;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.common.BrowserId;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.match.internal.Match;
import pl.net.orlik.match.internal.MatchRepository;

/**
 * The match module's API: create a match, show it, sign up and withdraw. Callers (e.g. the quick list) decide who
 * may do it; this decides what happens — places, waiting list, closing time.
 */
@Service
@Transactional
public class MatchSignups {

    /** A match can be planned at most this far ahead. */
    static final int MAX_DAYS_AHEAD = 366;

    private final MatchRepository matches;
    private final Clock clock;

    MatchSignups(MatchRepository matches, Clock clock) {
        this.matches = matches;
        this.clock = clock;
    }

    /** A quick list match; fails with {@code MATCH_DATE_OUT_OF_RANGE} for a past or too distant date. */
    public UUID createQuickListMatch(MatchDetails details) {
        Instant now = Instant.now(clock);
        Instant startsAt = ZonedDateTime.of(details.date(), details.time(), PlatformTime.ZONE).toInstant();
        if (!startsAt.isAfter(now) || startsAt.isAfter(now.plus(Duration.ofDays(MAX_DAYS_AHEAD)))) {
            throw new DomainException(MatchErrorCode.MATCH_DATE_OUT_OF_RANGE, Map.of("maxDays", MAX_DAYS_AHEAD));
        }
        return matches.save(Match.quickList(details, now)).id();
    }

    /** @param viewer the browser asking, to mark its own entries */
    @Transactional(readOnly = true)
    public MatchView view(UUID matchId, Optional<BrowserId> viewer) {
        return find(matchId).toView(viewer);
    }

    public MatchView signUp(UUID matchId, String name, BrowserId browser) {
        Match match = findLocked(matchId);
        match.signUp(name, browser, Instant.now(clock));
        matches.flush();
        return match.toView(Optional.of(browser));
    }

    public MatchView withdraw(UUID matchId, UUID signupId, BrowserId browser) {
        Match match = findLocked(matchId);
        match.withdraw(signupId, browser, Instant.now(clock));
        matches.flush();
        return match.toView(Optional.of(browser));
    }

    private Match find(UUID matchId) {
        return matches.findById(matchId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }

    private Match findLocked(UUID matchId) {
        return matches.findLocked(matchId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }
}
