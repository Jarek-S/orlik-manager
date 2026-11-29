package pl.net.orlik.match;

import pl.net.orlik.common.ErrorCategory;
import pl.net.orlik.common.ErrorCode;

/** Sign-up rules a request can break. */
public enum MatchErrorCode implements ErrorCode {

    /** The organizer closed the sign-ups. */
    SIGNUPS_CLOSED(ErrorCategory.INVALID),
    /** The match has started (or is over): no more signing up or withdrawing. */
    MATCH_STARTED(ErrorCategory.INVALID),
    /** One browser may have at most {@code max} entries in a match (oneself and friends). */
    BROWSER_SIGNUP_LIMIT(ErrorCategory.INVALID),
    /** The match day and hour must be in the future and at most {@code maxDays} ahead. */
    MATCH_DATE_OUT_OF_RANGE(ErrorCategory.INVALID);

    private final ErrorCategory category;

    MatchErrorCode(ErrorCategory category) {
        this.category = category;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }
}
