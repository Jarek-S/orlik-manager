package pl.net.orlik.invitation.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * A link for one person to take over one player's profile; works once. Changed only with the player's row locked
 * ({@link pl.net.orlik.group.GroupPlayers}), so no version of its own.
 */
@Entity
@Table(name = "invitation")
public class Invitation {

    static final Duration VALID_FOR = Duration.ofDays(7);

    enum Status {
        /** Waits to be used; may have expired. */
        PENDING,
        ACCEPTED,
        /** Taken back or replaced by a newer link. */
        REVOKED
    }

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "player_id", nullable = false, updatable = false)
    private UUID playerId;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "accepted_by")
    private UUID acceptedBy;

    protected Invitation() {
    }

    Invitation(UUID playerId, String tokenHash, UUID createdBy, Instant now) {
        this.playerId = playerId;
        this.tokenHash = tokenHash;
        this.status = Status.PENDING;
        this.expiresAt = now.plus(VALID_FOR);
        this.createdAt = now;
        this.createdBy = createdBy;
    }

    boolean usable(Instant now) {
        return status == Status.PENDING && now.isBefore(expiresAt);
    }

    void accept(UUID accountId, Instant now) {
        status = Status.ACCEPTED;
        acceptedAt = now;
        acceptedBy = accountId;
    }

    boolean acceptedBy(UUID accountId) {
        return accountId.equals(acceptedBy);
    }

    UUID getPlayerId() {
        return playerId;
    }

    Instant getExpiresAt() {
        return expiresAt;
    }
}
