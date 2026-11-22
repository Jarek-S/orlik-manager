package pl.net.orlik.common.graphql;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code orlik.graphql}: limits checked before a query runs, so one request cannot make the server do unbounded
 * work (e.g. {@code group { matches { group { matches ... } } }} or hundreds of aliased fields).
 *
 * @param maxDepth      deepest nesting of fields ({@code me { id }} is 2)
 * @param maxComplexity number of fields in the whole query, aliases counted separately
 */
@ConfigurationProperties("orlik.graphql")
record GraphQlLimitsProperties(int maxDepth, int maxComplexity) {

    GraphQlLimitsProperties {
        if (maxDepth < 1 || maxComplexity < 1) {
            throw new IllegalArgumentException("orlik.graphql.max-depth and max-complexity must be positive");
        }
    }
}
