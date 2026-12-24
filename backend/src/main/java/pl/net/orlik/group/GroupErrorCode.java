package pl.net.orlik.group;

import pl.net.orlik.common.ErrorCategory;
import pl.net.orlik.common.ErrorCode;

public enum GroupErrorCode implements ErrorCode {

    /** The group has as many players as it may; parameter {@code max}. */
    GROUP_FULL(ErrorCategory.LIMITED),
    /** Possible only with a player without an account (inviting): this profile is already somebody's. */
    PLAYER_HAS_ACCOUNT(ErrorCategory.CONFLICT),
    /** The account already has a profile in the group and cannot take over another one. */
    ALREADY_IN_GROUP(ErrorCategory.CONFLICT),
    /** A group always has an owner: they hand it over first. */
    OWNER_CANNOT_LEAVE(ErrorCategory.CONFLICT);

    private final ErrorCategory category;

    GroupErrorCode(ErrorCategory category) {
        this.category = category;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }
}
