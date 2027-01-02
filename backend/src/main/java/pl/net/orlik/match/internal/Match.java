package pl.net.orlik.match.internal;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.UuidGenerator;
import pl.net.orlik.common.BrowserId;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.common.UserText;
import pl.net.orlik.match.MatchDetails;
import pl.net.orlik.match.MatchErrorCode;
import pl.net.orlik.match.MatchView;
import pl.net.orlik.match.SignupStatus;
import pl.net.orlik.match.TeamSide;
import pl.net.orlik.pitch.PitchPlace;

/**
 * A match with its sign-ups and its two teams — one aggregate: every change of the entries goes through here, with
 * the row locked ({@link MatchRepository#findLocked}), so two people never get the last place at the same time.
 * Only confirmed entries play in a team: an entry that leaves the list leaves its team too.
 */
@Entity
@Table(name = "match")
public class Match {

    /** One browser: oneself and up to two friends. */
    static final int MAX_ENTRIES_PER_BROWSER = 3;

    /** For one team, as many as a result may have. */
    static final int MAX_GOALS = 99;

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, updatable = false)
    private MatchMode mode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private MatchStatus status;

    @Column(name = "match_date", nullable = false)
    private LocalDate matchDate;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    /** Typed in; {@code null}: a match of a group on one of its pitches ({@link #pitchId}). */
    @Column(name = "venue_text")
    private String venue;

    @Column(name = "signup_limit", nullable = false)
    private int signupLimit;

    @Column(name = "note")
    private String note;

    @Column(name = "signups_closed", nullable = false)
    private boolean signupsClosed;

    @Column(name = "lineups_published", nullable = false)
    private boolean lineupsPublished;

    /** This and the fields up to {@link #updatedBy}: only in a match of a group, {@code null} in a quick list one. */
    @Column(name = "group_id", updatable = false)
    private UUID groupId;

    @Column(name = "pitch_id")
    private UUID pitchId;

    /** With the goalkeeper, if they play with one. */
    @Column(name = "players_per_team")
    private Integer playersPerTeam;

    @Column(name = "with_goalkeeper")
    private Boolean withGoalkeeper;

    /** Until when members sign up; at the latest the kick-off. */
    @Column(name = "signup_deadline")
    private Instant signupDeadline;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Column(name = "updated_by")
    private UUID updatedBy;

    /** This and the two fields below: only in a match called off; the reason is optional. */
    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    @Column(name = "cancellation_reason")
    private String cancellationReason;

    /**
     * In a match of a group: the player who picks the teams, signed up for it or not; {@code null}: nobody, the owner
     * and admins do.
     */
    @Column(name = "selector_player_id")
    private UUID selectorPlayerId;

    /** Only in a match of a group that has started; {@code null}: not typed in. */
    @Embedded
    private Score score;

    /**
     * In a quick list: the entry of the person who picks the teams instead of the organizer; {@code null}: nobody, the organizer does.
     * An id, not an association: the entry is one of {@link #signups} anyway.
     */
    @Column(name = "selector_signup_id")
    private UUID selectorId;

    /** SHA-256 of the selector link's token — the token itself is shown once and never stored. */
    @Column(name = "selector_token_hash")
    private String selectorTokenHash;

    /** The browser that opened the selector link: it picks the teams too (besides the one that added the entry). */
    @Column(name = "selector_browser_hash")
    private String selectorBrowserHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "match", cascade = CascadeType.ALL)
    @BatchSize(size = 100)
    private List<Signup> signups = new ArrayList<>();

    @OneToMany(mappedBy = "match", cascade = CascadeType.ALL)
    @BatchSize(size = 100)
    private List<MatchTeam> teams = new ArrayList<>();

    @OneToMany(mappedBy = "match", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    private List<LineupEntry> lineup = new ArrayList<>();

    /** Only in a match of a group that has started. */
    @OneToMany(mappedBy = "match", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    private List<MatchEvent> events = new ArrayList<>();

    protected Match() {
    }

    /** A quick list match: first come, first served. */
    public static Match quickList(MatchDetails details, Instant now) {
        Match match = new Match(MatchMode.QUICK_LIST, now);
        match.setDetails(details);
        return match;
    }

    /** A match of a group, among its own players. */
    static Match ofGroup(UUID groupId, GroupMatchDetails details, UUID createdBy, Instant now) {
        Match match = new Match(MatchMode.GROUP, now);
        match.groupId = groupId;
        match.createdBy = createdBy;
        match.setGroupDetails(details, createdBy);
        return match;
    }

    private Match(MatchMode mode, Instant now) {
        this.mode = mode;
        this.status = MatchStatus.SCHEDULED;
        this.createdAt = now;
        this.updatedAt = now;
        for (TeamSide side : TeamSide.values()) {
            teams.add(new MatchTeam(this, side));
        }
    }

    private void setGroupDetails(GroupMatchDetails details, UUID changedBy) {
        int twoTeams = 2 * details.playersPerTeam();
        if (details.signupLimit() < twoTeams) {
            throw new DomainException(MatchErrorCode.TOO_FEW_PLACES, Map.of("min", twoTeams));
        }
        this.matchDate = details.date();
        this.startsAt = KickOff.at(details.date(), details.time());
        this.pitchId = details.pitchId();
        this.venue = details.pitchId() == null ? UserText.clean(details.venue()) : null;
        this.playersPerTeam = details.playersPerTeam();
        this.withGoalkeeper = details.withGoalkeeper();
        this.signupLimit = details.signupLimit();
        this.signupDeadline = startsAt.minus(Duration.ofHours(details.signupsEndHoursBefore()));
        setNote(details.note());
        this.updatedBy = changedBy;
    }

    private void setNote(String note) {
        this.note = cleanOrNull(note);
    }

    private static String cleanOrNull(String text) {
        return text == null || text.isBlank() ? null : UserText.clean(text);
    }

    /** As {@link #changeDetails}, in a match of a group. */
    void changeGroupDetails(GroupMatchDetails details, UUID changedBy, Instant now) {
        requireOpen(now);
        setGroupDetails(details, changedBy);
        assignPlaces();
        updatedAt = now;
    }

    /** Called off, until the kick-off: whoever signed up still sees the match, and nothing in it changes any more. */
    void cancel(String reason, UUID admin, Instant now) {
        requireOpen(now);
        status = MatchStatus.CANCELLED;
        cancelledAt = now;
        cancelledBy = admin;
        cancellationReason = cleanOrNull(reason);
        updatedBy = admin;
        updatedAt = now;
    }

    /** Only a match ahead that nobody is signed up for disappears; the others are called off. */
    void requireDeletable(Instant now) {
        requireOpen(now);
        if (active().findAny().isPresent()) {
            throw new DomainException(MatchErrorCode.MATCH_HAS_SIGNUPS);
        }
    }

    /**
     * An admin hands picking the teams to a player of the group; {@code null}: to nobody. Also after the kick-off: the
     * teams change at the pitch.
     */
    void choosePlayerAsSelector(UUID playerId, UUID admin, Instant now) {
        requireNotCancelled();
        selectorPlayerId = playerId;
        updatedBy = admin;
        updatedAt = now;
    }

    /** Typed in or corrected at any time after the kick-off; {@code null} takes it back. */
    void setScore(Score score, UUID account, Instant now) {
        requireStarted(now);
        this.score = score;
        updatedBy = account;
        updatedAt = now;
    }

    /**
     * A goal, as the last one so far; at any time after the kick-off. The scorer and whoever assisted were on the
     * list. Neither the result nor the teams change: the result may be typed in without goals, and teams picked in
     * the app may differ from those at the pitch.
     */
    void addGoal(GoalDetails goal, UUID account, Instant now) {
        requireStarted(now);
        requireOnTheList(goal.scorerId());
        if (goal.assistId() != null) {
            requireOnTheList(goal.assistId());
        }
        if (events.stream().filter(event -> event.side() == goal.side()).count() >= MAX_GOALS) {
            throw new DomainException(MatchErrorCode.GOAL_LIMIT, Map.of("max", MAX_GOALS));
        }
        int seq = events.stream().mapToInt(MatchEvent::seq).max().orElse(0) + 1;
        events.add(MatchEvent.goal(this, seq, goal, account, now));
        updatedBy = account;
        updatedAt = now;
    }

    /** Takes a goal back; nothing changes when it is already gone. */
    void removeGoal(UUID goalId, UUID account, Instant now) {
        requireStarted(now);
        if (events.removeIf(event -> event.id().equals(goalId))) {
            updatedBy = account;
            updatedAt = now;
        }
    }

    private void requireOnTheList(UUID playerId) {
        if (!activeOf(playerId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND)).confirmed()) {
            throw new DomainException(MatchErrorCode.NOT_ON_THE_LIST);
        }
    }

    /** The player left the group or lost the account: an admin chooses somebody else. Nothing changes for others. */
    void dismissSelector(UUID playerId, Instant now) {
        if (playerId.equals(selectorPlayerId)) {
            selectorPlayerId = null;
            updatedAt = now;
        }
    }

    /** A player of the group signs up, until the deadline; nothing changes for one already signed up. */
    void signUp(UUID playerId, UUID account, Instant now) {
        requireOpen(now);
        if (!now.isBefore(signupDeadline)) {
            throw new DomainException(MatchErrorCode.SIGNUPS_CLOSED);
        }
        enter(playerId, account, false, now);
    }

    /**
     * An admin signs a player up, also after the deadline. Once the match has started the list says who played:
     * whoever is added is on it, however many there are.
     */
    void addByAdmin(UUID playerId, UUID admin, Instant now) {
        requireNotCancelled();
        boolean onTheList = activeOf(playerId).filter(Signup::confirmed).isPresent();
        enter(playerId, admin, true, now);
        if (started(now) && !onTheList) {
            confirmAsLast(activeOf(playerId).orElseThrow());
            updatedBy = admin;
            updatedAt = now;
        }
    }

    /**
     * An admin takes a player out. Once the match has started they did not play: nobody who waits takes the place,
     * and whoever has a goal or an assist stays until it is taken back.
     */
    void removeByAdmin(UUID playerId, UUID admin, Instant now) {
        requireNotCancelled();
        if (!started(now)) {
            withdraw(playerId, now);
            return;
        }
        activeOf(playerId).ifPresent(signup -> {
            if (events.stream().anyMatch(event -> event.involves(playerId))) {
                throw new DomainException(MatchErrorCode.PLAYER_HAS_GOALS);
            }
            signup.withdraw(now);
            lineup.removeIf(entry -> entry.signup().equals(signup));
            updatedBy = admin;
            updatedAt = now;
        });
    }

    /**
     * A player withdraws, until the kick-off; the first who waits takes a freed place.
     * Nothing changes for one not signed up.
     */
    void withdraw(UUID playerId, Instant now) {
        requireOpen(now);
        activeOf(playerId).ifPresent(signup -> leave(signup, now));
    }

    /**
     * An admin moves somebody who waits onto the list, as its last one, or somebody from the list to the top of the
     * waiting list. The place taken or freed moves the neighbour across: the last on the list or the first who waits.
     * Once the match has started only onto the list, and nobody else moves.
     */
    void move(UUID playerId, boolean ontoList, Instant now) {
        requireNotCancelled();
        if (!ontoList) {
            requireOpen(now);
        }
        Signup moved = activeOf(playerId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
        if (moved.confirmed() == ontoList) {
            return;
        }
        if (started(now)) {
            confirmAsLast(moved);
            updatedAt = now;
            return;
        }
        List<Signup> queue = new ArrayList<>(active().sorted(QUEUE_ORDER).toList());
        queue.remove(moved);
        queue.add(Math.min(ontoList ? signupLimit - 1 : signupLimit, queue.size()), moved);
        renumber(queue);
        assignPlaces();
    }

    /** On the list as its last one, before everybody who waits; also above the limit. */
    private void confirmAsLast(Signup signup) {
        List<Signup> queue = new ArrayList<>(active().sorted(QUEUE_ORDER).toList());
        queue.remove(signup);
        queue.add((int) queue.stream().filter(Signup::confirmed).count(), signup);
        renumber(queue);
        signup.place(true);
    }

    private static void renumber(List<Signup> queue) {
        for (int i = 0; i < queue.size(); i++) {
            queue.get(i).moveTo(i + 1);
        }
    }

    private void enter(UUID playerId, UUID addedBy, boolean byAdmin, Instant now) {
        Signup signup = signups.stream().filter(entry -> entry.ofPlayer(playerId)).findFirst().orElse(null);
        if (signup != null && signup.active()) {
            return;
        }
        SignupStatus status = nextStatus();
        int queueNo = nextQueueNo();
        if (signup == null) {
            signup = Signup.ofPlayer(this, playerId);
            signups.add(signup);
        }
        signup.enter(status, addedBy, byAdmin, queueNo, now);
    }

    private Optional<Signup> activeOf(UUID playerId) {
        return active().filter(signup -> signup.ofPlayer(playerId)).findFirst();
    }

    /** Everybody to be named in the match: players signed up, the waiting ones too, and the selector. */
    List<UUID> playerIds() {
        return Stream.concat(active().map(Signup::playerId), Stream.ofNullable(selectorPlayerId)).toList();
    }

    UUID groupId() {
        return groupId;
    }

    boolean isCancelled() {
        return status == MatchStatus.CANCELLED;
    }

    UUID pitchId() {
        return pitchId;
    }

    /**
     * @param pitch where {@link #pitchId} is; {@code null} without one
     * @param names by player id; none for somebody whose name has been removed
     * @param me    the viewer's player; {@code null} for an operator
     * @param manages the viewer runs the group: like the selector, they see the teams before they are published
     */
    GroupMatchView toGroupView(PitchPlace pitch, Map<UUID, String> names, UUID me, boolean manages) {
        boolean seesTeams = lineupsPublished || manages || selectedByPlayer(me);
        List<GroupMatchView.SignupView> entries = new ArrayList<>();
        int waitlistPosition = 0;
        // Everybody confirmed comes before everybody who waits: assignPlaces, nextStatus and confirmAsLast keep it so
        for (Signup signup : active().sorted(QUEUE_ORDER).toList()) {
            entries.add(new GroupMatchView.SignupView(signup.playerId(), names.get(signup.playerId()),
                    signup.confirmed() ? SignupStatus.CONFIRMED : SignupStatus.WAITLIST,
                    signup.confirmed() ? null : ++waitlistPosition, signup.playerId().equals(me),
                    seesTeams ? sideOf(signup) : null));
        }
        return new GroupMatchView(id, matchDate, startsAt.atZone(PlatformTime.ZONE).toLocalTime(), startsAt, pitchId,
                pitch == null ? venue : pitch.name(), pitch == null ? null : pitch.address(), playersPerTeam,
                withGoalkeeper, signupLimit, signupDeadline,
                (int) Duration.between(signupDeadline, startsAt).toHours(), note, cancelledAt, cancellationReason,
                selectorPlayerId == null ? null : new GroupMatchView.SelectorView(selectorPlayerId,
                        names.get(selectorPlayerId), selectorPlayerId.equals(me)),
                lineupsPublished, seesTeams ? teamViews() : List.of(), score,
                events.stream().sorted(Comparator.comparingInt(MatchEvent::seq))
                        .map(event -> event.toGoalView(names)).toList(),
                entries);
    }

    private void setDetails(MatchDetails details) {
        this.matchDate = details.date();
        this.startsAt = KickOff.at(details.date(), details.time());
        this.venue = UserText.clean(details.venue());
        this.signupLimit = details.signupLimit();
        setNote(details.note());
    }

    /** Confirmed while there is a free place, otherwise on the waiting list. */
    public void signUp(String name, BrowserId browser, Instant now) {
        requireOpen(now);
        if (signupsClosed) {
            throw new DomainException(MatchErrorCode.SIGNUPS_CLOSED);
        }
        long fromBrowser = active().filter(signup -> signup.addedBy(browser)).count();
        if (fromBrowser >= MAX_ENTRIES_PER_BROWSER) {
            throw new DomainException(MatchErrorCode.BROWSER_SIGNUP_LIMIT, Map.of("max", MAX_ENTRIES_PER_BROWSER));
        }
        requireNewName(name);
        signups.add(new Signup(this, UserText.clean(name), nextStatus(), browser, nextQueueNo(), now));
    }

    /** The browser withdraws one of its own entries; the first on the waiting list takes a freed place. */
    public void withdraw(UUID signupId, BrowserId browser, Instant now) {
        requireOpen(now);
        Signup signup = activeEntry(signupId);
        if (!signup.addedBy(browser)) {
            throw new DomainException(CommonErrorCode.ACCESS_DENIED);
        }
        leave(signup, now);
    }

    /**
     * The organizer adds someone by name: like signing up, but also when the sign-ups are closed and without the
     * per-browser limit; nobody's browser may withdraw it, only the organizer.
     */
    public void addByOrganizer(String name, Instant now) {
        requireOpen(now);
        requireNewName(name);
        signups.add(Signup.byOrganizer(this, UserText.clean(name), nextStatus(), nextQueueNo(), now));
    }

    /** The organizer removes any entry (kept as withdrawn); the first on the waiting list takes a freed place. */
    public void removeByOrganizer(UUID signupId, Instant now) {
        requireOpen(now);
        leave(activeEntry(signupId), now);
    }

    /**
     * New day, hour, place, limit or note. A bigger limit moves people up from the waiting list; a smaller one
     * moves the latest confirmed back to the top of it.
     */
    public void changeDetails(MatchDetails details, Instant now) {
        requireOpen(now);
        setDetails(details);
        assignPlaces();
        updatedAt = now;
    }

    /** Closed: nobody signs up any more (withdrawing and the organizer's changes still work). */
    public void closeSignups(boolean closed, Instant now) {
        requireOpen(now);
        signupsClosed = closed;
        updatedAt = now;
    }

    /**
     * The organizer puts a confirmed person into a team ({@code null}: out of the teams). Teams are picked once
     * the sign-ups are closed (or the match has started) and change from then on at any time, also after the
     * match: they are often changed at the pitch, when somebody does not come.
     */
    public void assignToTeam(UUID signupId, TeamSide side, Instant now) {
        requireTeamsOpen(now);
        Signup signup = activeEntry(signupId);
        if (side == null) {
            lineup.removeIf(entry -> entry.signup().equals(signup));
        } else {
            if (!signup.confirmed()) {
                throw new DomainException(MatchErrorCode.NOT_ON_THE_LIST);
            }
            putInTeam(signup, team(side));
        }
        updatedAt = now;
    }

    /** As {@link #assignToTeam}, for a player of the group; {@code NOT_FOUND} for one not signed up. */
    void assignPlayerToTeam(UUID playerId, TeamSide side, Instant now) {
        assignToTeam(activeOf(playerId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND)).id(), side,
                now);
    }

    /** The player is the one chosen to pick the teams. */
    boolean selectedByPlayer(UUID playerId) {
        return playerId != null && playerId.equals(selectorPlayerId);
    }

    /**
     * Everybody on the list into the two teams at random, half and half (the first team gets one more when the
     * number is odd); replaces the teams so far.
     */
    public void drawTeams(RandomGenerator random, Instant now) {
        requireTeamsOpen(now);
        List<Signup> players = new ArrayList<>(active().filter(Signup::confirmed).sorted(QUEUE_ORDER).toList());
        Collections.shuffle(players, random);
        for (int i = 0; i < players.size(); i++) {
            putInTeam(players.get(i), team(i % 2 == 0 ? TeamSide.HOME : TeamSide.AWAY));
        }
        updatedAt = now;
    }

    /** Nobody in the teams (their names stay). */
    public void clearTeams(Instant now) {
        requireTeamsOpen(now);
        lineup.clear();
        updatedAt = now;
    }

    /** Blank = the default name in the page's language. */
    public void renameTeam(TeamSide side, String name, Instant now) {
        requireTeamsOpen(now);
        team(side).rename(name);
        updatedAt = now;
    }

    /** Published: players see the teams (and later changes at once); not published: only the organizer. */
    public void publishLineups(boolean published, Instant now) {
        requireTeamsOpen(now);
        lineupsPublished = published;
        updatedAt = now;
    }

    /**
     * The organizer hands picking the teams to a person on the list or the waiting list, the way a group's selector
     * picks them; {@code null}: nobody, the organizer picks them. Another person (or nobody) takes the rights away
     * from the one before, the selector link too. Also after the kick-off: the teams change at the pitch.
     */
    public void chooseSelector(UUID signupId, Instant now) {
        UUID chosen = signupId == null ? null : activeEntry(signupId).id();
        if (!Objects.equals(chosen, selectorId)) {
            selectorId = chosen;
            selectorTokenHash = null;
            selectorBrowserHash = null;
        }
        updatedAt = now;
    }

    /**
     * A new selector link, for a selector whose entry the organizer added or who uses another phone: the old link
     * stops working and the browser that opened it stops picking the teams. {@code NO_SELECTOR} when nobody is chosen.
     */
    public void replaceSelectorLink(String tokenHash, Instant now) {
        if (selectorId == null) {
            throw new DomainException(MatchErrorCode.NO_SELECTOR);
        }
        selectorTokenHash = tokenHash;
        selectorBrowserHash = null;
        updatedAt = now;
    }

    /** The selector link opened: this browser picks the teams from now on (one browser — the latest to open it). */
    public void claimSelector(BrowserId browser, Instant now) {
        selectorBrowserHash = browser.hash();
        updatedAt = now;
    }

    /** The browser picks the teams: it added the selector's entry or opened the selector link. */
    public boolean selectedBy(Optional<BrowserId> browser) {
        return selectorId != null && browser
                .map(id -> id.hash().equals(selectorBrowserHash) || active().anyMatch(
                        signup -> signup.id().equals(selectorId) && signup.addedBy(id)))
                .orElse(false);
    }

    /** After the match: nothing changes any more. */
    public void markPlayed(Instant now) {
        status = MatchStatus.PLAYED;
        updatedAt = now;
    }

    /** Someone signed up at all — also when they withdrew later, or the organizer added them. */
    public boolean hadSignups() {
        return !signups.isEmpty();
    }

    /** Day and hour in the platform's zone, place, limit and note — to plan the next date the same way. */
    public MatchDetails details() {
        return new MatchDetails(matchDate, startsAt.atZone(PlatformTime.ZONE).toLocalTime(), venue, signupLimit,
                note);
    }

    public MatchView toView(Optional<BrowserId> viewer) {
        List<Signup> ordered = active().sorted(QUEUE_ORDER).toList();
        List<MatchView.SignupView> entries = new ArrayList<>();
        int waitlistPosition = 0;
        for (Signup signup : ordered.stream().filter(Signup::confirmed).toList()) {
            entries.add(signup.toView(null, viewer, sideOf(signup), signup.id().equals(selectorId)));
        }
        for (Signup signup : ordered.stream().filter(entry -> !entry.confirmed()).toList()) {
            entries.add(signup.toView(++waitlistPosition, viewer, null, signup.id().equals(selectorId)));
        }
        ZonedDateTime local = startsAt.atZone(PlatformTime.ZONE);
        return new MatchView(id, matchDate, local.toLocalTime(), startsAt, venue, signupLimit, note, signupsClosed,
                status == MatchStatus.PLAYED, lineupsPublished, teamViews(), List.copyOf(entries), selectedBy(viewer));
    }

    private List<MatchView.TeamView> teamViews() {
        return teams.stream().sorted(Comparator.comparing(MatchTeam::side)).map(MatchTeam::toView).toList();
    }

    public UUID id() {
        return id;
    }

    /**
     * The entry leaves (kept as withdrawn): the first on the waiting list takes a freed place, and a selector who
     * leaves stops picking the teams.
     */
    private void leave(Signup signup, Instant now) {
        signup.withdraw(now);
        if (signup.id().equals(selectorId)) {
            chooseSelector(null, now);
        }
        assignPlaces();
    }

    /**
     * In a quick list teams are picked from who is on the list in the end: after the sign-ups are closed or the
     * kick-off. In a group at any time, unless the match is called off: its sign-ups may last until the kick-off.
     */
    private void requireTeamsOpen(Instant now) {
        if (mode == MatchMode.GROUP) {
            requireNotCancelled();
        } else if (!signupsClosed && now.isBefore(startsAt)) {
            throw new DomainException(MatchErrorCode.SIGNUPS_OPEN);
        }
    }

    /** Still ahead and not called off. */
    void requireOpen(Instant now) {
        requireNotCancelled();
        if (started(now)) {
            throw new DomainException(MatchErrorCode.MATCH_STARTED);
        }
    }

    private boolean started(Instant now) {
        return !now.isBefore(startsAt);
    }

    private void requireStarted(Instant now) {
        requireNotCancelled();
        if (!started(now)) {
            throw new DomainException(MatchErrorCode.MATCH_NOT_STARTED);
        }
    }

    private void requireNotCancelled() {
        if (status == MatchStatus.CANCELLED) {
            throw new DomainException(MatchErrorCode.MATCH_CANCELLED);
        }
    }

    /**
     * The first {@code signupLimit} active entries in the queue are confirmed, the rest wait. Signing up and
     * moving up keep this order anyway, so a withdrawal or a bigger limit moves up the first who wait and a
     * smaller limit moves the latest confirmed back to the top of the waiting list.
     */
    private void assignPlaces() {
        List<Signup> ordered = active().sorted(QUEUE_ORDER).toList();
        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).place(i < signupLimit);
        }
        lineup.removeIf(entry -> !entry.signup().confirmed());
    }

    /** Into the team, out of the other one: the entry moves, so the person is never in both. */
    private void putInTeam(Signup signup, MatchTeam team) {
        lineup.stream().filter(entry -> entry.signup().equals(signup)).findFirst().ifPresentOrElse(
                entry -> entry.moveTo(team), () -> lineup.add(new LineupEntry(this, team, signup)));
    }

    private TeamSide sideOf(Signup signup) {
        return lineup.stream().filter(entry -> entry.signup().equals(signup)).findFirst()
                .map(LineupEntry::side).orElse(null);
    }

    private MatchTeam team(TeamSide side) {
        return teams.stream().filter(team -> team.side() == side).findFirst().orElseThrow();
    }

    /** Two entries with one name could not be told apart on the list and in the teams. */
    private void requireNewName(String name) {
        if (active().anyMatch(signup -> signup.named(name))) {
            throw new DomainException(MatchErrorCode.NAME_TAKEN, Map.of("name", UserText.clean(name)));
        }
    }

    private Signup activeEntry(UUID signupId) {
        return active().filter(entry -> entry.id().equals(signupId)).findFirst()
                .orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }

    private Stream<Signup> active() {
        return signups.stream().filter(Signup::active);
    }

    private SignupStatus nextStatus() {
        return confirmed() < signupLimit ? SignupStatus.CONFIRMED : SignupStatus.WAITLIST;
    }

    /** After everybody, also those who have withdrawn. */
    private int nextQueueNo() {
        return signups.stream().mapToInt(Signup::queueNo).max().orElse(0) + 1;
    }

    private long confirmed() {
        return active().filter(Signup::confirmed).count();
    }

    /** The order of signing up, unless an admin has moved somebody. */
    private static final Comparator<Signup> QUEUE_ORDER =
            Comparator.comparingInt(Signup::queueNo);

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Match match && id != null && id.equals(match.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
