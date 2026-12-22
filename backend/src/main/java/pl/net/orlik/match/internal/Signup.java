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

    @Column(name = "guest_name", nullable = false, updatable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private SignupStatus status;

    @Column(name = "signed_at", nullable = false, updatable = false)
    private Instant signedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    /** SHA-256 of the cookie of the browser that added the entry; {@code null} when the organizer added it. */
    @Column(name = "browser_hash", updatable = false)
    private String browserHash;

    @Column(name = "added_by_organizer", nullable = false, updatable = false)
    private boolean addedByOrganizer;

    protected Signup() {
    }

    Signup(Match match, String name, SignupStatus status, BrowserId browser, Instant now) {
        this.match = match;
        this.name = name;
        this.status = status;
        this.browserHash = browser.hash();
        this.signedAt = now;
    }

    /** Added by the organizer: no browser owns it. */
    static Signup byOrganizer(Match match, String name, SignupStatus status, Instant now) {
        Signup signup = new Signup();
        signup.match = match;
        signup.name = name;
        signup.status = status;
        signup.signedAt = now;
        signup.addedByOrganizer = true;
        return signup;
    }

    UUID id() {
        return id;
    }

    Instant signedAt() {
        return signedAt;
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
