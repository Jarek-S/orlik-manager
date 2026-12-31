package pl.net.orlik.pitch;

import pl.net.orlik.common.ErrorCategory;
import pl.net.orlik.common.ErrorCode;

public enum PitchErrorCode implements ErrorCode {

    /** The group has as many pitches as it may; parameter {@code max}. */
    PITCH_LIMIT(ErrorCategory.LIMITED);

    private final ErrorCategory category;

    PitchErrorCode(ErrorCategory category) {
        this.category = category;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }
}
