package pl.net.orlik.group.internal;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import pl.net.orlik.group.GroupRole;

public interface PlayerRepository extends JpaRepository<Player, UUID> {

    @Query("select p.role from Player p where p.group.id = :groupId and p.accountId = :accountId")
    Optional<GroupRole> findRole(UUID groupId, UUID accountId);

    /** The account's profiles with their groups, closed groups last. */
    @Query("""
            select p from Player p join fetch p.group g where p.accountId = :accountId
            order by case when g.closedAt is null then 0 else 1 end, p.joinedAt, p.id""")
    List<Player> findWithGroups(UUID accountId);

    @Query("select p from Player p where p.group.id = :groupId and p.status = ACTIVE order by p.joinedAt, p.id")
    List<Player> findInGroup(UUID groupId);

    /** Those who left, the most recent first. */
    @Query("select p from Player p where p.group.id = :groupId and p.status = LEFT order by p.leftAt desc, p.id")
    List<Player> findFormer(UUID groupId);

    @Query("select count(p) from Player p where p.group.id = :groupId and p.status = ACTIVE")
    long countInGroup(UUID groupId);

    @Query("""
            select p.id from Player p
            where p.group.id = :groupId and p.accountId is null and p.status = ACTIVE""")
    List<UUID> findIdsWithoutAccount(UUID groupId);

    /** A player on the list. {@code SELECT … FOR UPDATE}: others wait until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Player p where p.id = :id and p.status = ACTIVE")
    Optional<Player> findLocked(UUID id);

    /** As {@link #findLocked}, for somebody who left. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Player p where p.id = :id and p.status = LEFT")
    Optional<Player> findFormerLocked(UUID id);

    /** As {@link #findLocked}, for the account's own profile. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Player p where p.group.id = :groupId and p.accountId = :accountId")
    Optional<Player> findOwnLocked(UUID groupId, UUID accountId);

    /** As {@link #findLocked}, for the account's profiles in all groups, also closed ones. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Player p where p.accountId = :accountId order by p.id")
    List<Player> findAllOwnLocked(UUID accountId);

    /** Everybody in the group, also those who left. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Player p where p.group.id = :groupId order by p.id")
    List<Player> findAllLocked(UUID groupId);

    @Query("select p.id from Player p where p.group.id = :groupId and p.accountId = :accountId")
    Optional<UUID> findOwnId(UUID groupId, UUID accountId);
}
