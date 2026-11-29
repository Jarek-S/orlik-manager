package pl.net.orlik.common.graphql;

import graphql.ErrorClassification;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.graphql.execution.ErrorType;
import pl.net.orlik.common.ErrorCategory;
import pl.net.orlik.common.ErrorCode;

/** Builds the platform's GraphQL errors: classification from the category, {@code code} always in extensions. */
final class GraphQlErrors {

    static final String CODE = "code";
    static final String PARAMETERS = "parameters";

    private GraphQlErrors() {
    }

    static GraphQLError of(ErrorCode code, String message, Map<String, Object> parameters,
            DataFetchingEnvironment environment) {
        Map<String, Object> extensions = new LinkedHashMap<>();
        extensions.put(CODE, code.name());
        if (!parameters.isEmpty()) {
            extensions.put(PARAMETERS, parameters);
        }
        return GraphqlErrorBuilder.newError(environment)
                .errorType(classification(code.category()))
                .message(message)
                .extensions(extensions)
                .build();
    }

    static ErrorClassification classification(ErrorCategory category) {
        return switch (category) {
            case INVALID, CONFLICT, LIMITED -> ErrorType.BAD_REQUEST;
            case UNAUTHENTICATED -> ErrorType.UNAUTHORIZED;
            case NOT_FOUND -> ErrorType.NOT_FOUND;
            case FORBIDDEN -> ErrorType.FORBIDDEN;
            case INTERNAL -> ErrorType.INTERNAL_ERROR;
        };
    }
}
