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
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import pl.net.orlik.common.UserText;
import pl.net.orlik.match.MatchView;
import pl.net.orlik.match.TeamSide;

/** One of the two teams of a match; changed only through {@link Match}. */
@Entity
@Table(name = "match_team")
class MatchTeam {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false, updatable = false)
    private Match match;

    @Enumerated(EnumType.STRING)
    @Column(name = "side", nullable = false, updatable = false)
    private TeamSide side;

    /** {@code null}: the default name in the page's language. */
    @Column(name = "name")
    private String name;

    protected MatchTeam() {
    }

    MatchTeam(Match match, TeamSide side) {
        this.match = match;
        this.side = side;
    }

    TeamSide side() {
        return side;
    }

    /** Blank = back to the default name. */
    void rename(String name) {
        this.name = name == null || name.isBlank() ? null : UserText.clean(name);
    }

    MatchView.TeamView toView() {
        return new MatchView.TeamView(side, name);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof MatchTeam team && id != null && id.equals(team.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
