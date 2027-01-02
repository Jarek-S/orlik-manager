package pl.net.orlik.match;

import pl.net.orlik.common.ErrorCategory;
import pl.net.orlik.common.ErrorCode;

/** Sign-up rules a request can break. */
public enum MatchErrorCode implements ErrorCode {

    /** The organizer closed the sign-ups. */
    SIGNUPS_CLOSED(ErrorCategory.INVALID),
    /** The match has started (or is over): no more signing up or withdrawing. */
    MATCH_STARTED(ErrorCategory.INVALID),
    /** There is no result and there are no goals before the kick-off. */
    MATCH_NOT_STARTED(ErrorCategory.INVALID),
    /** The match has been called off: nothing in it changes any more. */
    MATCH_CANCELLED(ErrorCategory.INVALID),
    /** Somebody is signed up: the match is called off, so that they see it, instead of deleted. */
    MATCH_HAS_SIGNUPS(ErrorCategory.INVALID),
    /** One browser may have at most {@code max} entries in a match (oneself and friends). */
    BROWSER_SIGNUP_LIMIT(ErrorCategory.INVALID),
    /** Somebody with this name is already on the list or on the waiting list (case and extra spaces aside). */
    NAME_TAKEN(ErrorCategory.INVALID),
    /** Teams are picked only once the sign-ups are closed (or the match has started). */
    SIGNUPS_OPEN(ErrorCategory.INVALID),
    /** Only a person on the list (not on the waiting list) plays in a team, scores and assists. */
    NOT_ON_THE_LIST(ErrorCategory.INVALID),
    /** A selector link needs a selector: the organizer chooses who picks the teams first. */
    NO_SELECTOR(ErrorCategory.INVALID),
    /** The match day and hour must be in the future and at most {@code maxDays} ahead. */
    MATCH_DATE_OUT_OF_RANGE(ErrorCategory.INVALID),
    /** Fewer places than two full teams need: at least {@code min}. */
    TOO_FEW_PLACES(ErrorCategory.INVALID),
    /** Whoever has a goal or an assist recorded played in the match: the goal is taken back first. */
    PLAYER_HAS_GOALS(ErrorCategory.INVALID),
    /** A team may have at most {@code max} goals recorded. */
    GOAL_LIMIT(ErrorCategory.INVALID),
    /** A group may have at most {@code max} matches ahead. */
    MATCH_LIMIT(ErrorCategory.INVALID);

    private final ErrorCategory category;

    MatchErrorCode(ErrorCategory category) {
        this.category = category;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }
}
