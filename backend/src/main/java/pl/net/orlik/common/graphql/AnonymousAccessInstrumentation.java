package pl.net.orlik.common.graphql;

import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationFieldFetchParameters;
import graphql.schema.DataFetcher;
import graphql.schema.GraphQLFieldDefinition;
import org.springframework.stereotype.Component;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;

/**
 * Deny by default: a request without a token may use only root fields marked {@code @anonymous} in the schema
 * (e.g. the quick list). Any other root field fails with {@code UNAUTHENTICATED} before its data fetcher runs —
 * a new query or mutation cannot be opened to everyone by forgetting a check. HTTP security lets {@code /graphql}
 * through without a token for this reason; a token, when present, is still validated there.
 */
@Component
class AnonymousAccessInstrumentation extends SimplePerformantInstrumentation {

    static final String DIRECTIVE = "anonymous";

    @Override
    public DataFetcher<?> instrumentDataFetcher(DataFetcher<?> dataFetcher,
            InstrumentationFieldFetchParameters parameters, InstrumentationState state) {
        if (parameters.getExecutionStepInfo().getPath().getLevel() != 1) {
            return dataFetcher;
        }
        GraphQLFieldDefinition field = parameters.getExecutionStepInfo().getFieldDefinition();
        if (field.getName().startsWith("__") || field.hasAppliedDirective(DIRECTIVE)) {
            return dataFetcher;
        }
        Visitor visitor = parameters.getExecutionContext().getGraphQLContext().get(Visitor.CONTEXT_KEY);
        if (visitor != null && visitor.authenticated()) {
            return dataFetcher;
        }
        return environment -> {
            throw new DomainException(CommonErrorCode.UNAUTHENTICATED);
        };
    }
}
