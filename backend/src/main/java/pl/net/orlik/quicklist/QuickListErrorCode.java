package pl.net.orlik.quicklist;

import pl.net.orlik.common.ErrorCategory;
import pl.net.orlik.common.ErrorCode;

public enum QuickListErrorCode implements ErrorCode {

    /** The list behind the link has expired (and its entries are deleted). */
    QUICK_LIST_EXPIRED(ErrorCategory.NOT_FOUND),
    /** The organizer link is wrong or was replaced by a new one. */
    ORGANIZER_LINK_INVALID(ErrorCategory.NOT_FOUND);

    private final ErrorCategory category;

    QuickListErrorCode(ErrorCategory category) {
        this.category = category;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }
}
