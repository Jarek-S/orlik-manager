package pl.net.orlik.account.internal;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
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
    private final EntityManager entityManager;
    private final Clock clock;

    AccountRegistration(AccountRepository accounts, OperatorProperties operatorProperties,
                        EntityManager entityManager, Clock clock) {
        this.accounts = accounts;
        this.operatorProperties = operatorProperties;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /**
     * Two parallel first requests of a new user both try to insert: one of them fails on the unique
     * {@code keycloak_sub} with {@code DataIntegrityViolationException} and the caller repeats the call.
     *
     * @throws AccountDeletedException for a token of a deleted account
     */
    @Transactional
    public CurrentAccount signIn(TokenIdentity identity) {
        Account account = accounts.findByKeycloakSub(identity.sub())
                .orElseGet(() -> accounts.saveAndFlush(new Account(identity, Instant.now(clock))));
        requireNotDeleted(account);
        boolean newOperator = !account.isOperator() && operatorProperties.matches(identity);
        if (newOperator || account.isOutdated(identity)) {
            // Read again under a lock: a deletion at the same moment must not get the e-mail or the role back
            entityManager.refresh(account, LockModeType.PESSIMISTIC_WRITE);
            requireNotDeleted(account);
            account.refresh(identity);
            if (newOperator) {
                account.grantOperator();
                log.info("Granted platform operator to account {} (orlik.operators)",
                        account.toCurrentAccount().id());
            }
        }
        return account.toCurrentAccount();
    }

    private static void requireNotDeleted(Account account) {
        if (account.isDeleted()) {
            throw new AccountDeletedException();
        }
    }
}
