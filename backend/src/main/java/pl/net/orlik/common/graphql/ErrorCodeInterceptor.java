package pl.net.orlik.common.graphql;

import graphql.ErrorClassification;
import graphql.ErrorType;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.introspection.IntrospectionDisabledError;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.stereotype.Component;
import pl.net.orlik.common.CommonErrorCode;
import reactor.core.publisher.Mono;

/**
 * One contract for clients: every error in a response has {@code extensions.code}. Errors raised by graphql-java
 * itself, before any data fetcher runs (syntax, unknown field, wrong argument type, introspection switched off), get
 * {@code INVALID_REQUEST};
 * errors from {@link DomainErrorResolver} already have their code.
 */
@Component
class ErrorCodeInterceptor implements WebGraphQlInterceptor {

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        return chain.next(request).map(response -> {
            List<GraphQLError> errors = response.getExecutionResult().getErrors();
            if (errors.stream().allMatch(ErrorCodeInterceptor::hasCode)) {
                return response;
            }
            return response.transform(builder -> builder.errors(errors.stream()
                    .map(error -> hasCode(error) ? error : withCode(error))
                    .toList()));
        });
    }

    private static boolean hasCode(GraphQLError error) {
        return error.getExtensions() != null && error.getExtensions().containsKey(GraphQlErrors.CODE);
    }

    private static GraphQLError withCode(GraphQLError error) {
        Map<String, Object> extensions = new LinkedHashMap<>();
        if (error.getExtensions() != null) {
            extensions.putAll(error.getExtensions());
        }
        CommonErrorCode code = isRequestError(error)
                ? CommonErrorCode.INVALID_REQUEST : CommonErrorCode.INTERNAL_ERROR;
        extensions.put(GraphQlErrors.CODE, code.name());
        return GraphqlErrorBuilder.newError()
                .message(error.getMessage())
                .locations(error.getLocations())
                .path(error.getPath())
                .errorType(error.getErrorType())
                .extensions(extensions)
                .build();
    }

    private static boolean isRequestError(GraphQLError error) {
        ErrorClassification type = error.getErrorType();
        return type == ErrorType.InvalidSyntax || type == ErrorType.ValidationError
                || type == ErrorType.OperationNotSupported
                || error instanceof IntrospectionDisabledError;
    }
}
