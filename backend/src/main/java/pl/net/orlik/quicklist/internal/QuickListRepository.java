package pl.net.orlik.quicklist.internal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface QuickListRepository extends JpaRepository<QuickList, UUID> {

    Optional<QuickList> findByPublicToken(String publicToken);

    Optional<QuickList> findByOrganizerTokenHash(String organizerTokenHash);

    boolean existsByPublicToken(String publicToken);

    /** The list the match is a date of (current or earlier). */
    @Query("select l from QuickList l join l.occurrences o where o.matchId = :matchId")
    Optional<QuickList> findByMatchId(UUID matchId);
}
