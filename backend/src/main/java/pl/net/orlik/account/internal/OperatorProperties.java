package pl.net.orlik.account.internal;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code orlik.operators}: the first platform operators, each given as a Keycloak {@code sub} or a verified e-mail.
 * The configuration only grants the role (on the next request); revoking is an operator's action in the platform.
 */
@ConfigurationProperties("orlik")
record OperatorProperties(List<String> operators) {

    OperatorProperties {
        operators = operators == null ? List.of() : List.copyOf(operators);
    }

    boolean matches(TokenIdentity identity) {
        return operators.stream().anyMatch(entry -> entry.equals(identity.sub())
                || identity.emailVerified() && entry.equalsIgnoreCase(identity.email()));
    }
}
