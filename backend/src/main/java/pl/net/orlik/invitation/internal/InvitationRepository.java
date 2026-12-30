package pl.net.orlik.invitation.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    Optional<Invitation> findByTokenHash(String tokenHash);

    /** Only the id: the invitation itself is to be read once the player is locked. */
    @Query("select i.playerId from Invitation i where i.tokenHash = :tokenHash")
    Optional<UUID> findPlayerId(String tokenHash);

    @Query("select i from Invitation i where i.playerId in :playerIds and i.status = PENDING order by i.id")
    List<Invitation> findPending(Collection<UUID> playerIds);

    @Modifying
    @Query("update Invitation i set i.status = REVOKED where i.playerId = :playerId and i.status = PENDING")
    void revokePending(UUID playerId);

    @Modifying
    @Query("update Invitation i set i.status = REVOKED where i.playerId in :playerIds and i.status = PENDING")
    void revokeAllPending(Collection<UUID> playerIds);
}
