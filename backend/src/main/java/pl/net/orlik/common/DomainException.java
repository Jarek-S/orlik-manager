package pl.net.orlik.common;

import java.util.Map;

/**
 * A broken business rule, reported to the client as a GraphQL error with {@code extensions.code} (and
 * {@code extensions.parameters} for the translated message, e.g. {@code {"max": 11}}).
 * The message is for logs and developers; users see the translation of the code.
 */
public class DomainException extends RuntimeException {

    private final ErrorCode code;
    private final Map<String, Object> parameters;

    public DomainException(ErrorCode code) {
        this(code, Map.of());
    }

    /** @param parameters values for the translated message: strings, numbers, booleans */
    public DomainException(ErrorCode code, Map<String, Object> parameters) {
        super(parameters.isEmpty() ? code.name() : code.name() + " " + parameters);
        this.code = code;
        this.parameters = Map.copyOf(parameters);
    }

    public ErrorCode code() {
        return code;
    }

    public Map<String, Object> parameters() {
        return parameters;
    }
}
