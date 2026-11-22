package pl.net.orlik.common;

/** Errors any module can raise; also used for failures that do not come from a {@link DomainException}. */
public enum CommonErrorCode implements ErrorCode {

    /** The query or input does not match the schema (unknown field, wrong type, syntax). */
    INVALID_REQUEST(ErrorCategory.INVALID),
    /** Input values break a rule (length, range, format). */
    INVALID_INPUT(ErrorCategory.INVALID),
    /** The query is nested too deeply or asks for too many fields ({@code orlik.graphql.*}). */
    QUERY_TOO_COMPLEX(ErrorCategory.INVALID),
    NOT_FOUND(ErrorCategory.NOT_FOUND),
    ACCESS_DENIED(ErrorCategory.FORBIDDEN),
    /** Optimistic locking: the object was changed by someone else since it was read. */
    CONCURRENT_MODIFICATION(ErrorCategory.CONFLICT),
    INTERNAL_ERROR(ErrorCategory.INTERNAL);

    private final ErrorCategory category;

    CommonErrorCode(ErrorCategory category) {
        this.category = category;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }
}
