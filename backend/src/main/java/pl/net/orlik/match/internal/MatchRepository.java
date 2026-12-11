package pl.net.orlik.match.internal;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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
}
