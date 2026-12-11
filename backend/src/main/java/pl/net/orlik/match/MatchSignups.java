package pl.net.orlik.match;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.common.BrowserId;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.match.internal.Match;
import pl.net.orlik.match.internal.MatchRepository;

/**
 * The match module's API: create a match, show it, sign up and withdraw, the organizer's changes and the teams.
 * Callers (e.g. the quick list) decide who may do it; this decides what happens — places, waiting list, closing
 * time, who plays in which team.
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
        requireDateInRange(details, now);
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

    /** The organizer adds a person by name (no browser owns the entry). */
    public MatchView addByOrganizer(UUID matchId, String name, Optional<BrowserId> viewer) {
        return change(matchId, viewer, (match, now) -> match.addByOrganizer(name, now));
    }

    /** The organizer removes any entry. */
    public MatchView removeByOrganizer(UUID matchId, UUID signupId, Optional<BrowserId> viewer) {
        return change(matchId, viewer, (match, now) -> match.removeByOrganizer(signupId, now));
    }

    /** New details; the same date rules as when creating ({@code MATCH_DATE_OUT_OF_RANGE}). */
    public MatchView changeDetails(UUID matchId, MatchDetails details, Optional<BrowserId> viewer) {
        return change(matchId, viewer, (match, now) -> {
            requireDateInRange(details, now);
            match.changeDetails(details, now);
        });
    }

    public MatchView closeSignups(UUID matchId, boolean closed, Optional<BrowserId> viewer) {
        return change(matchId, viewer, (match, now) -> match.closeSignups(closed, now));
    }

    /** A confirmed person into a team ({@code NOT_ON_THE_LIST} otherwise); {@code null}: out of the teams. */
    public MatchView assignToTeam(UUID matchId, UUID signupId, TeamSide side, Optional<BrowserId> viewer) {
        return change(matchId, viewer, (match, now) -> match.assignToTeam(signupId, side, now));
    }

    /** Everybody on the list into the two teams at random, half and half. */
    public MatchView drawTeams(UUID matchId, Optional<BrowserId> viewer) {
        return change(matchId, viewer, (match, now) -> match.drawTeams(ThreadLocalRandom.current(), now));
    }

    public MatchView clearTeams(UUID matchId, Optional<BrowserId> viewer) {
        return change(matchId, viewer, (match, now) -> match.clearTeams(now));
    }

    /** Blank = the default name. */
    public MatchView renameTeam(UUID matchId, TeamSide side, String name, Optional<BrowserId> viewer) {
        return change(matchId, viewer, (match, now) -> match.renameTeam(side, name, now));
    }

    public MatchView publishLineups(UUID matchId, boolean published, Optional<BrowserId> viewer) {
        return change(matchId, viewer, (match, now) -> match.publishLineups(published, now));
    }

    /** The person who picks the teams ({@code null}: nobody, the organizer picks them). */
    public MatchView chooseSelector(UUID matchId, UUID signupId, Optional<BrowserId> viewer) {
        return change(matchId, viewer, (match, now) -> match.chooseSelector(signupId, now));
    }

    /** A new selector link; the old one and the browser that opened it lose the rights. */
    public void replaceSelectorLink(UUID matchId, String tokenHash) {
        findLocked(matchId).replaceSelectorLink(tokenHash, Instant.now(clock));
        matches.flush();
    }

    /**
     * The selector link opened: this browser picks the teams of the match from now on.
     *
     * @return the match, or empty for a wrong or replaced link
     */
    public Optional<UUID> claimSelector(String tokenHash, BrowserId browser) {
        return matches.findBySelectorTokenHash(tokenHash).map(match -> {
            match.claimSelector(browser, Instant.now(clock));
            return match.id();
        });
    }

    /** The browser picks the teams of the match for the person chosen to. */
    @Transactional(readOnly = true)
    public boolean selectedBy(UUID matchId, BrowserId browser) {
        return find(matchId).selectedBy(Optional.of(browser));
    }

    /** Quick list matches still planned that kicked off before {@code cutoff}: due to be marked played. */
    @Transactional(readOnly = true)
    public List<UUID> quickListMatchesStartedBefore(Instant cutoff) {
        return matches.findQuickListScheduledBefore(cutoff);
    }

    /** Quick list matches played that kicked off before {@code cutoff}. */
    @Transactional(readOnly = true)
    public List<UUID> quickListMatchesPlayedBefore(Instant cutoff) {
        return matches.findQuickListPlayedBefore(cutoff);
    }

    /**
     * The match is over: no more changes. Returns what the next date needs.
     *
     * @return its details and whether anybody signed up (a weekly list counts dates nobody wanted)
     */
    public PlayedMatch markPlayed(UUID matchId) {
        Match match = findLocked(matchId);
        match.markPlayed(Instant.now(clock));
        return new PlayedMatch(match.details(), match.hadSignups());
    }

    /** @param hadSignups somebody signed up (also when they withdrew later) */
    public record PlayedMatch(MatchDetails details, boolean hadSignups) {
    }

    /** Deletes the matches with all their entries — only for data that is not kept (an expired quick list). */
    public void delete(Collection<UUID> matchIds) {
        matches.deleteAllById(matchIds);
    }

    private MatchView change(UUID matchId, Optional<BrowserId> viewer, BiConsumer<Match, Instant> change) {
        Match match = findLocked(matchId);
        change.accept(match, Instant.now(clock));
        matches.flush();
        return match.toView(viewer);
    }

    private static void requireDateInRange(MatchDetails details, Instant now) {
        Instant startsAt = ZonedDateTime.of(details.date(), details.time(), PlatformTime.ZONE).toInstant();
        if (!startsAt.isAfter(now) || startsAt.isAfter(now.plus(Duration.ofDays(MAX_DAYS_AHEAD)))) {
            throw new DomainException(MatchErrorCode.MATCH_DATE_OUT_OF_RANGE, Map.of("maxDays", MAX_DAYS_AHEAD));
        }
    }

    private Match find(UUID matchId) {
        return matches.findById(matchId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }

    private Match findLocked(UUID matchId) {
        return matches.findLocked(matchId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }
}
