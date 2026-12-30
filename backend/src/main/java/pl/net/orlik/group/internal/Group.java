package pl.net.orlik.group.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import pl.net.orlik.common.UserText;

/** A group of players. {@code group} is a reserved word in SQL and JPQL, hence the table and entity names. */
@Entity(name = "PlayerGroup")
@Table(name = "player_group")
public class Group {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Account ids, not associations: accounts belong to another module. */
    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    /** {@code null}: open. */
    @Column(name = "closed_at")
    private Instant closedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Group() {
    }

    public Group(String name, UUID createdBy, Instant now) {
        this.name = UserText.clean(name);
        this.createdAt = now;
        this.createdBy = createdBy;
        this.updatedAt = now;
        this.updatedBy = createdBy;
    }

    void close(UUID closedBy, Instant now) {
        this.closedAt = now;
        this.updatedAt = now;
        this.updatedBy = closedBy;
    }

    void reopen(UUID reopenedBy, Instant now) {
        this.closedAt = null;
        this.updatedAt = now;
        this.updatedBy = reopenedBy;
    }

    public boolean isClosed() {
        return closedAt != null;
    }

    Instant getClosedAt() {
        return closedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Group group && id != null && id.equals(group.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(getId());
    }
}
