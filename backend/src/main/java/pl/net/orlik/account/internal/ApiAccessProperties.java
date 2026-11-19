package pl.net.orlik.account.internal;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code orlik.security}: who may use the API besides a valid user token.
 *
 * @param allowedClients Keycloak clients whose tokens are accepted (claim {@code azp}, the client the user signed in
 *                       with). A new client in the realm with the {@code orlik-api} audience mapper is not accepted
 *                       until it is listed here.
 * @param allowedOrigins web origins (scheme, host, port) whose pages may call the API from a browser (CORS) — the
 *                       frontend's address; other sites' scripts get no response
 */
@ConfigurationProperties("orlik.security")
record ApiAccessProperties(List<String> allowedClients, List<String> allowedOrigins) {

    ApiAccessProperties {
        allowedClients = required("allowed-clients", allowedClients);
        allowedOrigins = required("allowed-origins", allowedOrigins);
        if (allowedOrigins.contains("*")) {
            throw new IllegalArgumentException("orlik.security.allowed-origins must list origins, not *");
        }
    }

    private static List<String> required(String name, List<String> values) {
        List<String> nonBlank = values == null ? List.of()
                : values.stream().map(String::strip).filter(value -> !value.isEmpty()).toList();
        if (nonBlank.isEmpty()) {
            throw new IllegalArgumentException("orlik.security." + name + " must list at least one value");
        }
        return nonBlank;
    }
}
