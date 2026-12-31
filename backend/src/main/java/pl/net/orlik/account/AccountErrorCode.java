package pl.net.orlik.account;

import pl.net.orlik.common.ErrorCategory;
import pl.net.orlik.common.ErrorCode;

public enum AccountErrorCode implements ErrorCode {

    /** The token is still valid, but its user has deleted the account; also the code of the HTTP 401 response. */
    ACCOUNT_DELETED(ErrorCategory.UNAUTHENTICATED);

    private final ErrorCategory category;

    AccountErrorCode(ErrorCategory category) {
        this.category = category;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }
}
