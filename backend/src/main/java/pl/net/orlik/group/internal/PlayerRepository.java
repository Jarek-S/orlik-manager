package pl.net.orlik.group.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import pl.net.orlik.group.GroupRole;

public interface PlayerRepository extends JpaRepository<Player, UUID> {

    @Query("select p.role from Player p where p.group.id = :groupId and p.accountId = :accountId")
    Optional<GroupRole> findRole(UUID groupId, UUID accountId);

    /** The account's profiles with their groups. */
    @Query("select p from Player p join fetch p.group where p.accountId = :accountId order by p.joinedAt, p.id")
    List<Player> findWithGroups(UUID accountId);

    @Query("select p from Player p where p.group.id = :groupId order by p.joinedAt, p.id")
    List<Player> findInGroup(UUID groupId);

    @Query("select count(p) from Player p where p.group.id = :groupId")
    long countInGroup(UUID groupId);
}
