package pl.net.orlik.match.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.group.GroupAccess;
import pl.net.orlik.group.GroupPlayers;
import pl.net.orlik.group.Membership;
import pl.net.orlik.group.PlayerDetached;
import pl.net.orlik.group.PlayersLeave;
import pl.net.orlik.match.MatchErrorCode;
import pl.net.orlik.match.TeamSide;
import pl.net.orlik.pitch.PitchPlace;
import pl.net.orlik.pitch.PitchPlaces;

/** A group's matches: every member sees them and signs up, the owner and admins plan them. */
@Service
@Transactional
public class GroupMatches {

    /** Several months of playing twice a week; keeps one account from filling the database, so cancelled ones count. */
    static final int MAX_UPCOMING = 50;
    static final int PAST_SHOWN = 20;
    /** Far more than anybody has called off in a row. */
    private static final int NEAREST_SEARCHED = 10;
    /** How long after the kick-off a match still is an upcoming one: people look it up on the way. */
    static final Duration STILL_ON = Duration.ofHours(3);

    private final MatchRepository matches;
    private final PitchPlaces pitches;
    private final GroupAccess access;
    private final GroupPlayers players;
    private final Clock clock;

    GroupMatches(MatchRepository matches, PitchPlaces pitches, GroupAccess access, GroupPlayers players,
                 Clock clock) {
        this.matches = matches;
        this.pitches = pitches;
        this.access = access;
        this.players = players;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public GroupMatchList inGroup(UUID groupId, CurrentAccount account) {
        access.requireView(groupId, account);
        return list(groupId, account);
    }

    /**
     * The nearest match of all the account's open groups: ahead, or already started if they play in it. Before it the
     * ones called off that they were signed up for and that would have been earlier, so that nobody goes there.
     */
    @Transactional(readOnly = true)
    public List<NearestMatch> nearest(CurrentAccount account) {
        Map<UUID, Membership> own = players.ownInOpenGroups(account.id()).stream()
                .collect(Collectors.toMap(Membership::groupId, Function.identity()));
        if (own.isEmpty()) {
            return List.of();
        }
        Instant now = Instant.now(clock);
        List<Match> nearest = new ArrayList<>();
        for (Match match : matches.findNearest(own.keySet(), own.values().stream().map(Membership::playerId).toList(),
                now, now.minus(STILL_ON), Limit.of(NEAREST_SEARCHED))) {
            nearest.add(match);
            if (!match.isCancelled()) {
                break;
            }
        }
        Names names = namesIn(nearest);
        return nearest.stream().map(match -> {
            Membership me = own.get(match.groupId());
            return new NearestMatch(me.groupId(), me.groupName(),
                    names.view(match, me.playerId(), me.manages()));
        }).toList();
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
        return list(groupId, account);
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
        return saved(groupId, account);
    }

    /** Called off, until the kick-off: it stays on the list, with the reason if given. */
    public GroupMatchList cancel(UUID matchId, String reason, CurrentAccount account) {
        UUID groupId = groupOf(matchId);
        managedBy(account, groupId, matchId).cancel(reason, account.id(), Instant.now(clock));
        return saved(groupId, account);
    }

    /** For good, until the kick-off and only while nobody is signed up; otherwise see {@link #cancel}. */
    public GroupMatchList delete(UUID matchId, CurrentAccount account) {
        UUID groupId = groupOf(matchId);
        Match match = managedBy(account, groupId, matchId);
        match.requireDeletable(Instant.now(clock));
        matches.delete(match);
        return saved(groupId, account);
    }

    /** The signed-in member signs up, until the deadline. */
    public GroupMatchList signUp(UUID matchId, CurrentAccount account) {
        UUID groupId = groupOf(matchId);
        UUID own = players.lockOwn(groupId, account);
        findLocked(matchId).signUp(own, account.id(), Instant.now(clock));
        return saved(groupId, account);
    }

    /** The signed-in member withdraws: also after the deadline, until the kick-off. */
    public GroupMatchList withdraw(UUID matchId, CurrentAccount account) {
        UUID groupId = groupOf(matchId);
        UUID own = players.lockOwn(groupId, account);
        findLocked(matchId).withdraw(own, Instant.now(clock));
        return saved(groupId, account);
    }

    /** An admin signs up anybody on the group's list, also after the deadline and the match. */
    public GroupMatchList addPlayer(UUID matchId, UUID playerId, CurrentAccount account) {
        UUID groupId = groupOf(matchId);
        access.requireManage(groupId, account);
        players.lockManaged(playerId, account);
        requireInGroup(playerId, groupId);
        findLocked(matchId).addByAdmin(playerId, account.id(), Instant.now(clock));
        return saved(groupId, account);
    }

    /** An admin takes anybody out of the match, also after it: see {@link Match#removeByAdmin}. */
    public GroupMatchList removePlayer(UUID matchId, UUID playerId, CurrentAccount account) {
        UUID groupId = groupOf(matchId);
        managedBy(account, groupId, matchId).removeByAdmin(playerId, account.id(), Instant.now(clock));
        return saved(groupId, account);
    }

    /** An admin moves somebody between the list and the waiting list; see {@link Match#move}. */
    public GroupMatchList movePlayer(UUID matchId, UUID playerId, boolean ontoList, CurrentAccount account) {
        UUID groupId = groupOf(matchId);
        managedBy(account, groupId, matchId).move(playerId, ontoList, Instant.now(clock));
        return saved(groupId, account);
    }

    /**
     * An admin chooses who picks the teams: anybody in the group with an account, signed up or not; {@code null}:
     * nobody, the owner and admins do.
     */
    public GroupMatchList chooseSelector(UUID matchId, UUID playerId, CurrentAccount account) {
        UUID groupId = groupOf(matchId);
        access.requireManage(groupId, account);
        if (playerId != null) {
            players.lockWithAccount(playerId, account);
            requireInGroup(playerId, groupId);
        }
        managedBy(account, groupId, matchId).choosePlayerAsSelector(playerId, account.id(), Instant.now(clock));
        return saved(groupId, account);
    }

    /** Into the team, out of the other one; no side: out of the teams. Who may: {@link #pickedBy}. */
    public GroupMatchList assignToTeam(UUID matchId, UUID playerId, TeamSide side, CurrentAccount account) {
        return changeTeams(matchId, account, (match, now) -> match.assignPlayerToTeam(playerId, side, now));
    }

    public GroupMatchList drawTeams(UUID matchId, CurrentAccount account) {
        return changeTeams(matchId, account, (match, now) -> match.drawTeams(ThreadLocalRandom.current(), now));
    }

    public GroupMatchList clearTeams(UUID matchId, CurrentAccount account) {
        return changeTeams(matchId, account, Match::clearTeams);
    }

    public GroupMatchList renameTeam(UUID matchId, TeamSide side, String name, CurrentAccount account) {
        return changeTeams(matchId, account, (match, now) -> match.renameTeam(side, name, now));
    }

    /** Published: the whole group sees the teams, and later changes at once. */
    public GroupMatchList publishLineups(UUID matchId, boolean published, CurrentAccount account) {
        return changeTeams(matchId, account, (match, now) -> match.publishLineups(published, now));
    }

    /** The result; {@code null} takes it back. Who may: {@link #pickedBy}, the same people as the teams. */
    public GroupMatchList setScore(UUID matchId, Score score, CurrentAccount account) {
        return changeTeams(matchId, account, (match, now) -> match.setScore(score, account.id(), now));
    }

    /** Who may: {@link #pickedBy}, as the result. */
    public GroupMatchList addGoal(UUID matchId, GoalDetails goal, CurrentAccount account) {
        return changeTeams(matchId, account, (match, now) -> match.addGoal(goal, account.id(), now));
    }

    public GroupMatchList removeGoal(UUID matchId, UUID goalId, CurrentAccount account) {
        return changeTeams(matchId, account, (match, now) -> match.removeGoal(goalId, account.id(), now));
    }

    private GroupMatchList changeTeams(UUID matchId, CurrentAccount account, BiConsumer<Match, Instant> change) {
        UUID groupId = groupOf(matchId);
        change.accept(pickedBy(account, groupId, matchId), Instant.now(clock));
        return saved(groupId, account);
    }

    /** The match, for its selector and those who run the group; {@code ACCESS_DENIED} for other members. */
    private Match pickedBy(CurrentAccount account, UUID groupId, UUID matchId) {
        if (access.manages(groupId, account)) {
            return managedBy(account, groupId, matchId);
        }
        UUID own = players.lockOwn(groupId, account);
        Match match = findLocked(matchId);
        if (!match.selectedByPlayer(own)) {
            throw new DomainException(CommonErrorCode.ACCESS_DENIED);
        }
        return match;
    }

    /** Whoever leaves the group plays in none of its matches ahead, nor picks their teams; those who wait move up. */
    @EventListener
    void on(PlayersLeave leave) {
        Instant now = Instant.now(clock);
        for (UUID matchId : matches.findAheadOf(leave.playerIds(), now)) {
            Match match = findLocked(matchId);
            leave.playerIds().forEach(playerId -> {
                match.withdraw(playerId, now);
                match.dismissSelector(playerId, now);
            });
        }
        matches.flush();
    }

    /** Without an account they still play, but cannot pick the teams. */
    @EventListener
    void on(PlayerDetached detached) {
        Instant now = Instant.now(clock);
        for (UUID matchId : matches.findAheadOf(List.of(detached.playerId()), now)) {
            findLocked(matchId).dismissSelector(detached.playerId(), now);
        }
        matches.flush();
    }

    private void requireInGroup(UUID playerId, UUID groupId) {
        if (!players.profile(playerId).groupId().equals(groupId)) {
            throw new DomainException(CommonErrorCode.NOT_FOUND);
        }
    }

    private GroupMatchList saved(UUID groupId, CurrentAccount account) {
        matches.flush();
        return list(groupId, account);
    }

    /** A stranger gets the same answer as for a match that does not exist. The group is locked before the match. */
    private Match managedBy(CurrentAccount account, UUID groupId, UUID matchId) {
        access.requireChange(groupId, account);
        return findLocked(matchId);
    }

    private Match findLocked(UUID matchId) {
        return matches.findLocked(matchId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }

    /** {@code NOT_FOUND} also for a quick list's match. */
    private UUID groupOf(UUID matchId) {
        return matches.findGroupId(matchId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }

    private GroupMatchList list(UUID groupId, CurrentAccount account) {
        Instant over = Instant.now(clock).minus(STILL_ON);
        List<Match> upcoming = matches.findByGroupIdAndStartsAtAfterOrderByStartsAtAscIdAsc(groupId, over);
        List<Match> past = matches.findByGroupIdAndStartsAtLessThanEqualOrderByStartsAtDescIdDesc(groupId, over,
                Limit.of(PAST_SHOWN));
        Names names = namesIn(Stream.concat(upcoming.stream(), past.stream()).toList());
        UUID me = players.own(groupId, account.id()).orElse(null);
        boolean manages = access.manages(groupId, account);
        Function<Match, GroupMatchView> view = match -> names.view(match, me, manages);
        return new GroupMatchList(upcoming.stream().map(view).toList(), past.stream().map(view).toList());
    }

    private Names namesIn(List<Match> shown) {
        return new Names(
                pitches.find(shown.stream().map(Match::pitchId).filter(Objects::nonNull).distinct().toList()),
                players.names(shown.stream().flatMap(match -> match.playerIds().stream()).distinct().toList()));
    }

    /** What matches only have ids of, read once for all that are shown. */
    private record Names(Map<UUID, PitchPlace> places, Map<UUID, String> people) {

        GroupMatchView view(Match match, UUID me, boolean manages) {
            return match.toGroupView(match.pitchId() == null ? null : places.get(match.pitchId()), people, me,
                    manages);
        }
    }
}
