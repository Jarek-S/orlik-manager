package pl.net.orlik.match.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import pl.net.orlik.match.TeamSide;

/**
 * A person from the list in one of the teams; changed only through {@link Match}. Moving to the other team changes
 * the entry (a new one would break the one-team-per-person constraint before the old one is deleted).
 */
@Entity
@Table(name = "lineup_entry")
class LineupEntry {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false, updatable = false)
    private Match match;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_team_id", nullable = false)
    private MatchTeam team;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "signup_id", nullable = false, updatable = false)
    private Signup signup;

    protected LineupEntry() {
    }

    LineupEntry(Match match, MatchTeam team, Signup signup) {
        this.match = match;
        this.team = team;
        this.signup = signup;
    }

    Signup signup() {
        return signup;
    }

    TeamSide side() {
        return team.side();
    }

    void moveTo(MatchTeam team) {
        this.team = team;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof LineupEntry entry && id != null && id.equals(entry.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
