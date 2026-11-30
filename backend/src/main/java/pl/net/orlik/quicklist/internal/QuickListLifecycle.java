package pl.net.orlik.quicklist.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.match.MatchDetails;
import pl.net.orlik.match.MatchSignups;

/**
 * What happens to a quick list over time, one list per call (one transaction each — a failure stops only that
 * list): after a match a weekly list moves on to the next week, and unused lists expire. Called by
 * {@link QuickListJobs}.
 */
@Service
@Transactional
public class QuickListLifecycle {

    private static final Logger log = LoggerFactory.getLogger(QuickListLifecycle.class);

    private final QuickListRepository lists;
    private final ExpiredQuickLists expired;
    private final MatchSignups matches;
    private final QuickListProperties properties;
    private final Clock clock;

    QuickListLifecycle(QuickListRepository lists, ExpiredQuickLists expired, MatchSignups matches,
            QuickListProperties properties, Clock clock) {
        this.lists = lists;
        this.expired = expired;
        this.matches = matches;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * The match is over. A weekly list gets its next date: the same weekday, hour (Polish time, also across a
     * change between summer and winter time), place, limit and note — or expires after too many dates in a row
     * nobody signed up for. A list that does not repeat waits for {@link #expireIfOver}.
     */
    public void finishMatch(UUID matchId) {
        MatchSignups.PlayedMatch played = matches.markPlayed(matchId);
        QuickList list = lists.findByMatchId(matchId).orElse(null);
        if (list == null || !list.currentMatchId().equals(matchId) || !list.repeatsWeekly()) {
            return;
        }
        Instant now = Instant.now(clock);
        if (list.countPlayedDate(played.hadSignups(), now) >= properties.maxEmptyDates()) {
            expire(list, now);
            return;
        }
        list.addDate(matches.createQuickListMatch(nextWeek(played.details(), now)), now);
    }

    /** A list whose last date (played, not repeating) is long over expires. */
    public void expireIfOver(UUID matchId) {
        lists.findByMatchId(matchId)
                .filter(list -> list.currentMatchId().equals(matchId) && !list.repeatsWeekly())
                .ifPresent(list -> expire(list, Instant.now(clock)));
    }

    /** @return how many traces of expired lists were deleted */
    public int forgetOldTraces() {
        return expired.deleteExpiredBefore(Instant.now(clock).minus(properties.keepExpiredTraces()));
    }

    /**
     * Deletes the list, its dates and all entries — anonymous data, not kept (unlike matches of groups). Only a
     * trace stays: the link then says "expired" and its token is never given out again.
     */
    private void expire(QuickList list, Instant now) {
        expired.add(list.publicToken(), now);
        List<UUID> matchIds = list.matchIds();
        lists.delete(list);
        lists.flush();
        matches.delete(matchIds);
        log.info("Quick list {} expired", list.publicToken());
    }

    /** A week later, or more weeks when the jobs did not run for a while: the first such date in the future. */
    private static MatchDetails nextWeek(MatchDetails played, Instant now) {
        LocalDate date = played.date().plusWeeks(1);
        while (!ZonedDateTime.of(date, played.time(), PlatformTime.ZONE).toInstant().isAfter(now)) {
            date = date.plusWeeks(1);
        }
        return new MatchDetails(date, played.time(), played.venue(), played.signupLimit(), played.note());
    }
}
