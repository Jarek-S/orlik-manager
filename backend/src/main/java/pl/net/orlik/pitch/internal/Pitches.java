package pl.net.orlik.pitch.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.group.GroupAccess;
import pl.net.orlik.pitch.PitchErrorCode;

/** A group's pitches: every member sees them, the owner and admins change them. */
@Service
@Transactional
public class Pitches {

    /** More than any real group plays on; keeps one account from filling the database. */
    static final int MAX_PITCHES = 20;

    private final PitchRepository pitches;
    private final GroupAccess access;
    private final Clock clock;

    Pitches(PitchRepository pitches, GroupAccess access, Clock clock) {
        this.pitches = pitches;
        this.access = access;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PitchView> inGroup(UUID groupId, CurrentAccount account) {
        access.requireView(groupId, account);
        return views(groupId);
    }

    public List<PitchView> add(UUID groupId, String name, String address, PitchSurface surface,
                               CurrentAccount account) {
        access.requireChange(groupId, account);
        if (pitches.countByGroupId(groupId) >= MAX_PITCHES) {
            throw new DomainException(PitchErrorCode.PITCH_LIMIT, Map.of("max", MAX_PITCHES));
        }
        pitches.save(new Pitch(groupId, name, address, surface, account.id(), Instant.now(clock)));
        return views(groupId);
    }

    public List<PitchView> update(UUID pitchId, String name, String address, PitchSurface surface,
                                  CurrentAccount account) {
        Pitch pitch = managedBy(account, pitchId);
        pitch.change(name, address, surface, account.id(), Instant.now(clock));
        return views(groupOf(pitchId));
    }

    /** For good, as nothing refers to a pitch yet; with matches, only one nobody has played on will be. */
    public List<PitchView> delete(UUID pitchId, CurrentAccount account) {
        Pitch pitch = managedBy(account, pitchId);
        UUID groupId = groupOf(pitchId);
        pitches.delete(pitch);
        return views(groupId);
    }

    /**
     * A stranger gets the same answer as for a pitch that does not exist. The group is locked before the pitch is
     * read, in the same order as when the group is deleted with everything in it.
     */
    private Pitch managedBy(CurrentAccount account, UUID pitchId) {
        access.requireChange(groupOf(pitchId), account);
        return pitches.findById(pitchId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }

    private UUID groupOf(UUID pitchId) {
        return pitches.findGroupId(pitchId).orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }

    private List<PitchView> views(UUID groupId) {
        return pitches.findInGroup(groupId).stream().map(Pitch::view).toList();
    }
}
