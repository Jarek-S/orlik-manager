package pl.net.orlik.common.graphql;

import graphql.execution.AbortExecutionException;
import java.util.Map;
import pl.net.orlik.common.CommonErrorCode;

/** graphql-java's abort with the platform's error code, so clients see {@code QUERY_TOO_COMPLEX}. */
class QueryLimitExceededException extends AbortExecutionException {

    private final String limit;
    private final int max;

    QueryLimitExceededException(String limit, int actual, int max) {
        super("Query " + limit + " " + actual + " exceeds the limit " + max);
        this.limit = limit;
        this.max = max;
    }

    @Override
    public Map<String, Object> getExtensions() {
        return Map.of(GraphQlErrors.CODE, CommonErrorCode.QUERY_TOO_COMPLEX.name(),
                GraphQlErrors.PARAMETERS, Map.of("limit", limit, "max", max));
    }
}
