package pl.net.orlik.common;

/** What kind of failure an {@link ErrorCode} is — decides the GraphQL error classification. */
public enum ErrorCategory {
    /** The request is wrong (input, state that does not allow the operation); repeating it will not help. */
    INVALID,
    /** The object does not exist — or the user may not know it exists. */
    NOT_FOUND,
    /** The operation needs a signed-in user. */
    UNAUTHENTICATED,
    /** The user is known but may not do this. */
    FORBIDDEN,
    /** Someone else changed the data in the meantime; reload and try again. */
    CONFLICT,
    /** A rate limit was hit; the same request may pass later. */
    LIMITED,
    /** A fault on the platform's side; details only in the server log. */
    INTERNAL
}
