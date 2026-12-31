package pl.net.orlik.pitch;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.pitch.internal.Pitches;

/** The pitches as other modules need them. Callers check who may see the group ({@code GroupAccess}). */
@Component
@Transactional(readOnly = true)
public class PitchPlaces {

    private final Pitches pitches;

    PitchPlaces(Pitches pitches) {
        this.pitches = pitches;
    }

    /** {@code NOT_FOUND} unless the pitch is on the group's list. */
    public void requireOnList(UUID pitchId, UUID groupId) {
        if (!pitches.onList(pitchId, groupId)) {
            throw new DomainException(CommonErrorCode.NOT_FOUND);
        }
    }

    /** By pitch id; also pitches that have left their group's list. */
    public Map<UUID, PitchPlace> find(Collection<UUID> pitchIds) {
        return pitches.places(pitchIds);
    }
}
