package pl.net.orlik.match.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.group.GroupAccess;
import pl.net.orlik.match.MatchErrorCode;
import pl.net.orlik.pitch.PitchPlace;
import pl.net.orlik.pitch.PitchPlaces;

/** A group's matches: every member sees them, the owner and admins plan them. */
@Service
@Transactional
public class GroupMatches {

    /** Several months of playing twice a week; keeps one account from filling the database. */
    static final int MAX_UPCOMING = 50;
    static final int PAST_SHOWN = 20;
    /** How long after the kick-off a match still is an upcoming one: people look it up on the way. */
    static final Duration STILL_ON = Duration.ofHours(3);

    private final MatchRepository matches;
    private final PitchPlaces pitches;
    private final GroupAccess access;
    private final Clock clock;

    GroupMatches(MatchRepository matches, PitchPlaces pitches, GroupAccess access, Clock clock) {
        this.matches = matches;
        this.pitches = pitches;
        this.access = access;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public GroupMatchList inGroup(UUID groupId, CurrentAccount account) {
        access.requireView(groupId, account);
        return list(groupId);
    }

    public GroupMatchList create(UUID groupId, GroupMatchDetails details, CurrentAccount account) {
        access.requireChange(groupId, account);
        Instant now = Instant.now(clock);
        KickOff.requireInRange(details.date(), details.time(), now);
        if (details.pitchId() != null) {
            pitches.requireOnList(details.pitchId(), groupId);
        }
        if (matches.countByGroupIdAndStartsAtAfter(groupId, now) >= MAX_UPCOMING) {
            throw new DomainException(MatchErrorCode.MATCH_LIMIT, Map.of("max", MAX_UPCOMING));
        }
        matches.saveAndFlush(Match.ofGroup(groupId, details, account.id(), now));
        return list(groupId);
    }

    /** Until the kick-off. A pitch that has left the group's list may stay in the match, but not come into it. */
    public GroupMatchList update(UUID matchId, GroupMatchDetails details, CurrentAccount account) {
        UUID groupId = groupOf(matchId);
        Match match = managedBy(account, groupId, matchId);
        Instant now = Instant.now(clock);
        match.requireOpen(now);
        KickOff.requireInRange(details.date(), details.time(), now);
        if (details.pitchId() != null && !details.pitchId().equals(match.pitchId())) {
            pitches.requireOnList(details.pitchId(), groupId);
        }
        match.changeGroupDetails(details, account.id(), now);
        matches.flush();
        return list(groupId);
    }

    /** For good, until the kick-off: nobody can sign up for a group's match yet, so nothing is lost with it. */
    public GroupMatchList delete(UUID matchId, CurrentAccount account) {
        UUID groupId = groupOf(matchId);
        Match match = managedBy(account, groupId, matchId);
        match.requireOpen(Instant.now(clock));
        matches.delete(match);
        matches.flush();
        return list(groupId);
    }

    /** A stranger gets the same answer as for a match that does not exist. The group is locked before the match. */
    private Match managedBy(CurrentAccount account, UUID groupId, UUID matchId) {
        access.requireChange(groupId, account);
        return matches.findLocked(matchId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }

    /** {@code NOT_FOUND} also for a quick list's match. */
    private UUID groupOf(UUID matchId) {
        return matches.findGroupId(matchId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }

    private GroupMatchList list(UUID groupId) {
        Instant over = Instant.now(clock).minus(STILL_ON);
        List<Match> upcoming = matches.findByGroupIdAndStartsAtAfterOrderByStartsAtAscIdAsc(groupId, over);
        List<Match> past = matches.findByGroupIdAndStartsAtLessThanEqualOrderByStartsAtDescIdDesc(groupId, over,
                Limit.of(PAST_SHOWN));
        Map<UUID, PitchPlace> places = pitches.find(Stream.concat(upcoming.stream(), past.stream())
                .map(Match::pitchId).filter(Objects::nonNull).distinct().toList());
        return new GroupMatchList(views(upcoming, places), views(past, places));
    }

    private static List<GroupMatchView> views(List<Match> matches, Map<UUID, PitchPlace> places) {
        return matches.stream()
                .map(match -> match.toGroupView(match.pitchId() == null ? null : places.get(match.pitchId())))
                .toList();
    }
}
