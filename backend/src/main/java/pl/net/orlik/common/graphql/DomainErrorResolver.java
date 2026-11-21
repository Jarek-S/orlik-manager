package pl.net.orlik.common.graphql;

import graphql.GraphQLError;
import graphql.schema.DataFetchingEnvironment;
import jakarta.validation.ConstraintViolationException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;

/**
 * The only translation of exceptions into GraphQL errors (thrown by controllers, services, data loaders).
 * Every error gets {@code extensions.code}; an unexpected exception becomes {@code INTERNAL_ERROR} with no details
 * for the client — those go to the log.
 */
@Component
class DomainErrorResolver extends DataFetcherExceptionResolverAdapter {

    private static final Logger log = LoggerFactory.getLogger(DomainErrorResolver.class);

    DomainErrorResolver() {
        setThreadLocalContextAware(true);
    }

    @Override
    protected GraphQLError resolveToSingleError(Throwable exception, DataFetchingEnvironment environment) {
        return switch (exception) {
            case DomainException domain ->
                    GraphQlErrors.of(domain.code(), domain.getMessage(), domain.parameters(), environment);
            case AccessDeniedException _ ->
                    GraphQlErrors.of(CommonErrorCode.ACCESS_DENIED, "Access denied", Map.of(), environment);
            case OptimisticLockingFailureException _ ->
                    GraphQlErrors.of(CommonErrorCode.CONCURRENT_MODIFICATION,
                            "Changed by someone else in the meantime", Map.of(), environment);
            case ConstraintViolationException invalid ->
                    GraphQlErrors.of(CommonErrorCode.INVALID_INPUT, invalid.getMessage(), Map.of(), environment);
            default -> {
                log.error("Unexpected error in GraphQL field {}", environment.getExecutionStepInfo().getPath(),
                        exception);
                yield GraphQlErrors.of(CommonErrorCode.INTERNAL_ERROR, "Internal error", Map.of(), environment);
            }
        };
    }
}
