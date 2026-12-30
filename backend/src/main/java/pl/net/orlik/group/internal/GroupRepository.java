package pl.net.orlik.group.internal;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Who locks both a player and their group locks the player first. */
public interface GroupRepository extends JpaRepository<Group, UUID> {

    /** {@code SELECT … FOR SHARE}: many changes in a group at once, but none while it is being closed or deleted. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select g from PlayerGroup g where g.id = :id")
    Optional<Group> findForChangeInside(UUID id);

    /** {@code SELECT … FOR UPDATE}, for closing, opening and deleting the group. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from PlayerGroup g where g.id = :id")
    Optional<Group> findLocked(UUID id);
}
