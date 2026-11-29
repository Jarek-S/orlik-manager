package pl.net.orlik.quicklist.internal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuickListRepository extends JpaRepository<QuickList, UUID> {

    Optional<QuickList> findByPublicToken(String publicToken);

    Optional<QuickList> findByOrganizerTokenHash(String organizerTokenHash);

    boolean existsByPublicToken(String publicToken);
}
