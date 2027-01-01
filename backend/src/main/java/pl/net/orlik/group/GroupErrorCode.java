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
    OWNER_CANNOT_LEAVE(ErrorCategory.CONFLICT),
    /** Deleting an account: its owner hands over or deletes every group first, also a closed one. */
    OWNS_GROUP(ErrorCategory.CONFLICT),
    /** Only somebody who can sign in may run the group or pick the teams of its match. */
    PLAYER_WITHOUT_ACCOUNT(ErrorCategory.CONFLICT),
    /** The group is handed over only to one of its admins. */
    NOT_AN_ADMIN(ErrorCategory.CONFLICT),
    /** Nothing in a closed group changes until its owner opens it again. */
    GROUP_CLOSED(ErrorCategory.CONFLICT),
    /** Only a closed group can be deleted. */
    GROUP_NOT_CLOSED(ErrorCategory.CONFLICT);

    private final ErrorCategory category;

    GroupErrorCode(ErrorCategory category) {
        this.category = category;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }
}
