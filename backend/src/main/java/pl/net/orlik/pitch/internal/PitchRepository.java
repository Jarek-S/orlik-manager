package pl.net.orlik.pitch.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PitchRepository extends JpaRepository<Pitch, UUID> {

    @Query("select p from Pitch p where p.groupId = :groupId and p.removedAt is null order by p.createdAt, p.id")
    List<Pitch> findInGroup(UUID groupId);

    long countByGroupIdAndRemovedAtIsNull(UUID groupId);

    @Query("select p.groupId from Pitch p where p.id = :id and p.removedAt is null")
    Optional<UUID> findGroupId(UUID id);

    boolean existsByIdAndGroupIdAndRemovedAtIsNull(UUID id, UUID groupId);
}
