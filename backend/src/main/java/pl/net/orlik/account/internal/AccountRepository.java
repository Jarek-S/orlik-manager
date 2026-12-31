package pl.net.orlik.account.internal;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByKeycloakSub(String keycloakSub);

    /** For deleting: waits for whoever uses the account ({@link #findForUse}) and makes later ones wait. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findLocked(UUID id);

    /** {@code SELECT … FOR SHARE}: the account is not deleted until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findForUse(UUID id);

    /** Deleted accounts whose user is still in Keycloak. */
    @Query("select a.id from Account a where a.deletedAt is not null and a.identityRemovedAt is null order by a.id")
    List<UUID> findIdsWithIdentityToRemove();
}
