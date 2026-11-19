package pl.net.orlik.account.internal;

import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.CurrentAccount;

/** Finds the account of a token's {@code sub}, creating it on the first request. */
@Service
class AccountRegistration {

    private static final Logger log = LoggerFactory.getLogger(AccountRegistration.class);

    private final AccountRepository accounts;
    private final OperatorProperties operatorProperties;
    private final Clock clock;

    AccountRegistration(AccountRepository accounts, OperatorProperties operatorProperties, Clock clock) {
        this.accounts = accounts;
        this.operatorProperties = operatorProperties;
        this.clock = clock;
    }

    /**
     * Two parallel first requests of a new user both try to insert: one of them fails on the unique
     * {@code keycloak_sub} with {@code DataIntegrityViolationException} and the caller repeats the call.
     */
    @Transactional
    public CurrentAccount signIn(TokenIdentity identity) {
        Account account = accounts.findByKeycloakSub(identity.sub())
                .map(existing -> {
                    existing.refresh(identity);
                    return existing;
                })
                .orElseGet(() -> accounts.saveAndFlush(new Account(identity, Instant.now(clock))));
        if (!account.isOperator() && operatorProperties.matches(identity)) {
            account.grantOperator();
            log.info("Granted platform operator to account {} (orlik.operators)", account.toCurrentAccount().id());
        }
        return account.toCurrentAccount();
    }
}
