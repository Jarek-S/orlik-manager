package pl.net.orlik.pitch.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import pl.net.orlik.common.UserText;
import pl.net.orlik.pitch.PitchPlace;

/** A place a group plays at. */
@Entity
@Table(name = "pitch")
class Pitch {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "group_id", nullable = false, updatable = false)
    private UUID groupId;

    @Column(name = "name", nullable = false)
    private String name;

    /** {@code null}: not given. */
    @Column(name = "address")
    private String address;

    @Enumerated(EnumType.STRING)
    @Column(name = "surface", nullable = false)
    private PitchSurface surface;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    /** When it left the group's list; matches played on it still show it. {@code null}: on the list. */
    @Column(name = "removed_at")
    private Instant removedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Pitch() {
    }

    Pitch(UUID groupId, String name, String address, PitchSurface surface, UUID createdBy, Instant now) {
        this.groupId = groupId;
        this.createdAt = now;
        this.createdBy = createdBy;
        change(name, address, surface, createdBy, now);
    }

    final void change(String name, String address, PitchSurface surface, UUID changedBy, Instant now) {
        this.name = UserText.clean(name);
        this.address = address == null || address.isBlank() ? null : UserText.clean(address);
        this.surface = surface;
        this.updatedAt = now;
        this.updatedBy = changedBy;
    }

    void remove(UUID changedBy, Instant now) {
        this.removedAt = now;
        this.updatedAt = now;
        this.updatedBy = changedBy;
    }

    UUID id() {
        return id;
    }

    PitchPlace place() {
        return new PitchPlace(name, address);
    }

    PitchView view() {
        return new PitchView(id, name, address, surface);
    }
}
