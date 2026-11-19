package pl.net.orlik.account.graphql;

import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import pl.net.orlik.account.CurrentAccount;

/** {@code me}: the account resolved from the request's token (schema type {@code Account}). */
@Controller
class MeController {

    @QueryMapping
    CurrentAccount me(@AuthenticationPrincipal CurrentAccount account) {
        return account;
    }
}
