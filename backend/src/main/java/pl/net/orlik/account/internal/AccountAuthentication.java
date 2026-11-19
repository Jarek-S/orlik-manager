package pl.net.orlik.account.internal;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import pl.net.orlik.account.CurrentAccount;

/** An authenticated request: the platform account as principal, the validated token as credentials. */
final class AccountAuthentication extends AbstractAuthenticationToken {

    private final CurrentAccount account;
    private final Jwt token;

    AccountAuthentication(CurrentAccount account, Jwt token) {
        super(List.of());
        this.account = account;
        this.token = token;
        setAuthenticated(true);
    }

    @Override
    public CurrentAccount getPrincipal() {
        return account;
    }

    @Override
    public Jwt getCredentials() {
        return token;
    }

    /** The account id — e.g. for {@code created_by} / {@code updated_by}. */
    @Override
    public String getName() {
        return account.id().toString();
    }
}
