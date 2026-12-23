package pl.net.orlik.invitation;

import pl.net.orlik.common.ErrorCategory;
import pl.net.orlik.common.ErrorCode;

public enum InvitationErrorCode implements ErrorCode {

    /** The link is wrong, used, replaced, revoked or expired; which one is not said. */
    INVITATION_INVALID(ErrorCategory.NOT_FOUND);

    private final ErrorCategory category;

    InvitationErrorCode(ErrorCategory category) {
        this.category = category;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }
}
