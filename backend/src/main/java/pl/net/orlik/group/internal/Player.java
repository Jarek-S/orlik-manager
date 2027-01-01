package pl.net.orlik.group.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import pl.net.orlik.common.UserText;
import pl.net.orlik.group.GroupRole;

/** A person's profile in one group; someone in three groups has three independent profiles. */
@Entity
@Table(name = "player")
public class Player {

    enum Status {
        ACTIVE,
        /** Left the group or was removed from it: off the list of players, without an account; may be restored. */
        LEFT,
        /** Deleted, but has played: an empty profile, without the name, stays only for those matches. */
        REMOVED
    }

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false, updatable = false)
    private Group group;

    /** {@code null}: a managed player, somebody without an account whose profile the admins run. */
    @Column(name = "account_id")
    private UUID accountId;

    /** {@code null} exactly when {@link Status#REMOVED}. */
    @Column(name = "display_name")
    private String displayName;

    /** {@code null}: none; two players may have the same one. */
    @Column(name = "shirt_number")
    private Integer shirtNumber;

    @Column(name = "birth_year")
    private Integer birthYear;

    @Column(name = "height_cm")
    private Integer heightCm;

    @Column(name = "weight_kg")
    private Integer weightKg;

    /** The whole group sees the {@link PlayerDetails}; only the person decides, so never without an account. */
    @Column(name = "details_shared", nullable = false)
    private boolean detailsShared;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    private GroupRole role;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    /** Set exactly when {@link Status#LEFT}. */
    @Column(name = "left_at")
    private Instant leftAt;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Player() {
    }

    /** The profile of the person who creates the group. */
    public static Player owner(Group group, UUID accountId, String displayName, Instant now) {
        Player player = new Player(group, displayName, GroupRole.OWNER, accountId, now);
        player.accountId = accountId;
        return player;
    }

    /** Somebody without an account, added by an admin ({@code addedBy}). */
    public static Player managed(Group group, String displayName, Integer shirtNumber, UUID addedBy, Instant now) {
        Player player = new Player(group, displayName, GroupRole.PLAYER, addedBy, now);
        player.shirtNumber = shirtNumber;
        return player;
    }

    private Player(Group group, String displayName, GroupRole role, UUID createdBy, Instant now) {
        this.group = group;
        this.displayName = UserText.clean(displayName);
        this.role = role;
        this.status = Status.ACTIVE;
        this.joinedAt = now;
        this.createdAt = now;
        this.createdBy = createdBy;
        this.updatedAt = now;
        this.updatedBy = createdBy;
    }

    void change(String displayName, Integer shirtNumber, UUID changedBy, Instant now) {
        this.displayName = UserText.clean(displayName);
        this.shirtNumber = shirtNumber;
        this.updatedAt = now;
        this.updatedBy = changedBy;
    }

    void changeDetails(PlayerDetails details, UUID changedBy, Instant now) {
        this.birthYear = details.birthYear();
        this.heightCm = details.heightCm();
        this.weightKg = details.weightKg();
        this.updatedAt = now;
        this.updatedBy = changedBy;
    }

    /** The person's own choice who sees their details: the whole group, or only they and those who run it. */
    void shareDetails(boolean shared, Instant now) {
        this.detailsShared = shared;
        this.updatedAt = now;
        this.updatedBy = accountId;
    }

    /** Somebody invited makes the profile their own. */
    public void claim(UUID accountId, String displayName, Instant now) {
        this.accountId = accountId;
        this.displayName = UserText.clean(displayName);
        this.updatedAt = now;
        this.updatedBy = accountId;
    }

    /**
     * Back to a player without an account; whoever had it loses access to the group and any role in it.
     * Their consent to show the details to the whole group ends too.
     */
    void detachAccount(UUID changedBy, Instant now) {
        this.accountId = null;
        this.detailsShared = false;
        this.role = GroupRole.PLAYER;
        this.updatedAt = now;
        this.updatedBy = changedBy;
    }

    /** Only for a profile with an account; a managed player is always a {@link GroupRole#PLAYER}. */
    void changeRole(GroupRole role, UUID changedBy, Instant now) {
        this.role = role;
        this.updatedAt = now;
        this.updatedBy = changedBy;
    }

    /** Off the list; whoever had the profile loses access to the group, as in {@link #detachAccount}. */
    void leave(UUID changedBy, Instant now) {
        detachAccount(changedBy, now);
        this.status = Status.LEFT;
        this.leftAt = now;
    }

    /** Back on the list, without an account: the person returns through a new invitation. */
    void restore(UUID changedBy, Instant now) {
        this.status = Status.ACTIVE;
        this.leftAt = null;
        this.updatedAt = now;
        this.updatedBy = changedBy;
    }

    /** Forgets who it was; matches played keep their number of people. */
    void removeData(UUID changedBy, Instant now) {
        detachAccount(changedBy, now);
        changeDetails(new PlayerDetails(null, null, null), changedBy, now);
        this.status = Status.REMOVED;
        this.leftAt = null;
        this.displayName = null;
        this.shirtNumber = null;
    }

    public UUID getId() {
        return id;
    }

    public Group getGroup() {
        return group;
    }

    public String getDisplayName() {
        return displayName;
    }

    Integer getShirtNumber() {
        return shirtNumber;
    }

    PlayerDetails getDetails() {
        return new PlayerDetails(birthYear, heightCm, weightKg);
    }

    boolean isDetailsShared() {
        return detailsShared;
    }

    GroupRole getRole() {
        return role;
    }

    Instant getLeftAt() {
        return leftAt;
    }

    public boolean hasAccount() {
        return accountId != null;
    }

    boolean belongsTo(UUID accountId) {
        return accountId.equals(this.accountId);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Player player && id != null && id.equals(player.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(getId());
    }
}
