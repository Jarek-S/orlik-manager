package pl.net.orlik.match.internal;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface MatchRepository extends JpaRepository<Match, UUID> {

    /** {@code SELECT … FOR UPDATE}: changes of entries wait for each other until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Match m where m.id = :id")
    Optional<Match> findLocked(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Match> findBySelectorTokenHash(String selectorTokenHash);

    /** Quick list matches still planned whose kick-off was before {@code cutoff}. */
    @Query("""
            select m.id from Match m
            where m.mode = pl.net.orlik.match.internal.MatchMode.QUICK_LIST
              and m.status = pl.net.orlik.match.internal.MatchStatus.SCHEDULED and m.startsAt < :cutoff""")
    List<UUID> findQuickListScheduledBefore(Instant cutoff);

    /** Quick list matches played whose kick-off was before {@code cutoff}. */
    @Query("""
            select m.id from Match m
            where m.mode = pl.net.orlik.match.internal.MatchMode.QUICK_LIST
              and m.status = pl.net.orlik.match.internal.MatchStatus.PLAYED and m.startsAt < :cutoff""")
    List<UUID> findQuickListPlayedBefore(Instant cutoff);

    /** Empty for a match without a group (a quick list one) too. */
    @Query("select m.groupId from Match m where m.id = :id and m.groupId is not null")
    Optional<UUID> findGroupId(UUID id);

    long countByGroupIdAndStartsAtAfter(UUID groupId, Instant time);

    List<Match> findByGroupIdAndStartsAtAfterOrderByStartsAtAscIdAsc(UUID groupId, Instant time);

    List<Match> findByGroupIdAndStartsAtLessThanEqualOrderByStartsAtDescIdDesc(UUID groupId, Instant time,
            Limit limit);

    /**
     * In the order of playing: matches ahead, and those the players have to do with — on the list of one that has
     * started after {@code over}, or signed up for one called off.
     */
    @Query("""
            select m from Match m
            where m.groupId in :groupIds and m.startsAt > :over
              and (m.status <> pl.net.orlik.match.internal.MatchStatus.CANCELLED and m.startsAt > :now
                or exists (select s.id from Signup s where s.match = m and s.playerId in :playerIds
                    and (s.status = pl.net.orlik.match.SignupStatus.CONFIRMED
                      or s.status = pl.net.orlik.match.SignupStatus.WAITLIST
                        and m.status = pl.net.orlik.match.internal.MatchStatus.CANCELLED)))
            order by m.startsAt, m.id""")
    List<Match> findNearest(Collection<UUID> groupIds, Collection<UUID> playerIds, Instant now, Instant over,
            Limit limit);

    /** The player was on the list (not on the waiting list) of a match that took place, started before {@code now}. */
    @Query("""
            select count(s) > 0 from Signup s
            where s.playerId = :playerId and s.status = pl.net.orlik.match.SignupStatus.CONFIRMED
              and s.match.status <> pl.net.orlik.match.internal.MatchStatus.CANCELLED and s.match.startsAt <= :now""")
    boolean existsPlayedBy(UUID playerId, Instant now);

    /** Matches ahead, not called off, that any of the players is signed up for or picks the teams of, in the order to lock them. */
    @Query("""
            select m.id from Match m
            where m.status <> pl.net.orlik.match.internal.MatchStatus.CANCELLED and m.startsAt > :now
              and (m.selectorPlayerId in :playerIds or exists (
                  select s.id from Signup s where s.match = m and s.playerId in :playerIds
                    and s.status <> pl.net.orlik.match.SignupStatus.WITHDRAWN))
            order by m.id""")
    List<UUID> findAheadOf(Collection<UUID> playerIds, Instant now);
}
