package pl.net.orlik.match.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import pl.net.orlik.common.BrowserId;
import pl.net.orlik.common.UserText;
import pl.net.orlik.match.MatchView;
import pl.net.orlik.match.SignupStatus;
import pl.net.orlik.match.TeamSide;

/** One entry of a match; changed only through {@link Match}. Withdrawn entries stay as history. */
@Entity
@Table(name = "signup")
class Signup {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false, updatable = false)
    private Match match;

    /** In a quick list; {@code null} for a player of the group ({@link #playerId}). */
    @Column(name = "guest_name", updatable = false)
    private String name;

    /** In a match of a group; one entry per player, used again when they come back after withdrawing. */
    @Column(name = "player_id", updatable = false)
    private UUID playerId;

    /** The account that signed the player up last: their own or an admin's. */
    @Column(name = "added_by")
    private UUID addedBy;

    /** The order of the list and the waiting list; differs from {@link #signedAt} once an admin moves somebody. */
    @Column(name = "queue_no", nullable = false)
    private int queueNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private SignupStatus status;

    @Column(name = "signed_at", nullable = false)
    private Instant signedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    /** SHA-256 of the cookie of the browser that added the entry; {@code null} when the organizer added it. */
    @Column(name = "browser_hash", updatable = false)
    private String browserHash;

    @Column(name = "added_by_organizer", nullable = false)
    private boolean addedByOrganizer;

    protected Signup() {
    }

    Signup(Match match, String name, SignupStatus status, BrowserId browser, int queueNo, Instant now) {
        this.match = match;
        this.name = name;
        this.status = status;
        this.browserHash = browser.hash();
        this.queueNo = queueNo;
        this.signedAt = now;
    }

    /** Added by the organizer: no browser owns it. */
    static Signup byOrganizer(Match match, String name, SignupStatus status, int queueNo, Instant now) {
        Signup signup = new Signup();
        signup.match = match;
        signup.name = name;
        signup.status = status;
        signup.signedAt = now;
        signup.addedByOrganizer = true;
        signup.queueNo = queueNo;
        return signup;
    }

    /** A player's entry, to be {@link #enter}ed. */
    static Signup ofPlayer(Match match, UUID playerId) {
        Signup signup = new Signup();
        signup.match = match;
        signup.playerId = playerId;
        return signup;
    }

    /** Signed up now, for the first time or again: at the end of the queue. */
    void enter(SignupStatus status, UUID addedBy, boolean byAdmin, int queueNo, Instant now) {
        this.status = status;
        this.addedBy = addedBy;
        this.addedByOrganizer = byAdmin;
        this.queueNo = queueNo;
        this.signedAt = now;
        this.withdrawnAt = null;
    }

    boolean ofPlayer(UUID playerId) {
        return playerId.equals(this.playerId);
    }

    UUID playerId() {
        return playerId;
    }

    int queueNo() {
        return queueNo;
    }

    void moveTo(int queueNo) {
        this.queueNo = queueNo;
    }

    UUID id() {
        return id;
    }

    /** The same person by the name: case, extra spaces and the way accents are written aside. */
    boolean named(String other) {
        return comparable(name).equals(comparable(other));
    }

    private static String comparable(String name) {
        return UserText.clean(name).toLowerCase(Locale.ROOT);
    }

    boolean active() {
        return status != SignupStatus.WITHDRAWN;
    }

    boolean confirmed() {
        return status == SignupStatus.CONFIRMED;
    }

    boolean addedBy(BrowserId browser) {
        return browserHash != null && browser.hash().equals(browserHash);
    }

    void withdraw(Instant now) {
        this.status = SignupStatus.WITHDRAWN;
        this.withdrawnAt = now;
    }

    /** On the list or on the waiting list. */
    void place(boolean confirmed) {
        this.status = confirmed ? SignupStatus.CONFIRMED : SignupStatus.WAITLIST;
    }

    MatchView.SignupView toView(Integer waitlistPosition, Optional<BrowserId> viewer, TeamSide team,
            boolean selector) {
        return new MatchView.SignupView(id, name, status, waitlistPosition, viewer.map(this::addedBy).orElse(false),
                team, selector);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Signup signup && id != null && id.equals(signup.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
