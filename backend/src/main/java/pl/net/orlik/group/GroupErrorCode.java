package pl.net.orlik.group;

import pl.net.orlik.common.ErrorCategory;
import pl.net.orlik.common.ErrorCode;

public enum GroupErrorCode implements ErrorCode {

    /** The group has as many players as it may; parameter {@code max}. */
    GROUP_FULL(ErrorCategory.LIMITED),
    /** Only a player without an account can be removed: the profile of somebody with one is theirs. */
    PLAYER_HAS_ACCOUNT(ErrorCategory.CONFLICT);

    private final ErrorCategory category;

    GroupErrorCode(ErrorCategory category) {
        this.category = category;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }
}
