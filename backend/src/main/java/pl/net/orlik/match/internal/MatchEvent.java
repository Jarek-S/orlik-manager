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
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import pl.net.orlik.match.TeamSide;

/** Something that happened in a match; recorded and taken back only through {@link Match}, never changed. */
@Entity
@Table(name = "match_event")
class MatchEvent {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false, updatable = false)
    private Match match;

    @Column(name = "seq", nullable = false, updatable = false)
    private int seq;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false)
    private MatchEventType type;

    /** The team the goal counts for, also an own goal. */
    @Enumerated(EnumType.STRING)
    @Column(name = "side", nullable = false, updatable = false)
    private TeamSide side;

    @Column(name = "player_id", nullable = false, updatable = false)
    private UUID playerId;

    @Column(name = "assist_player_id", updatable = false)
    private UUID assistPlayerId;

    @Column(name = "own_goal", nullable = false, updatable = false)
    private boolean ownGoal;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    protected MatchEvent() {
    }

    static MatchEvent goal(Match match, int seq, GoalDetails goal, UUID account, Instant now) {
        MatchEvent event = new MatchEvent();
        event.match = match;
        event.seq = seq;
        event.type = MatchEventType.GOAL;
        event.side = goal.side();
        event.playerId = goal.scorerId();
        event.assistPlayerId = goal.assistId();
        event.ownGoal = goal.ownGoal();
        event.createdAt = now;
        event.createdBy = account;
        return event;
    }

    UUID id() {
        return id;
    }

    int seq() {
        return seq;
    }

    TeamSide side() {
        return side;
    }

    /** The player scored or assisted. */
    boolean involves(UUID player) {
        return player.equals(playerId) || player.equals(assistPlayerId);
    }

    /** @param names by player id; none for somebody whose name has been removed */
    GroupMatchView.GoalView toGoalView(Map<UUID, String> names) {
        return new GroupMatchView.GoalView(id, side, new GroupMatchView.PersonView(playerId, names.get(playerId)),
                assistPlayerId == null ? null
                        : new GroupMatchView.PersonView(assistPlayerId, names.get(assistPlayerId)),
                ownGoal);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof MatchEvent event && id != null && id.equals(event.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
