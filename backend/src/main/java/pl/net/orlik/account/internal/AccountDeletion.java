package pl.net.orlik.account.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import pl.net.orlik.account.AccountDeleted;
import pl.net.orlik.account.AccountErrorCode;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.DomainException;

/**
 * Deletes accounts for good, in two steps: first everything in the platform, in one transaction, then the user in
 * Keycloak. The second one may fail without the person noticing; {@link AccountJobs} repeats it until it succeeds.
 */
@Service
public class AccountDeletion {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletion.class);

    private final AccountRepository accounts;
    private final KeycloakUsers keycloakUsers;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final Clock clock;

    AccountDeletion(AccountRepository accounts, KeycloakUsers keycloakUsers, ApplicationEventPublisher events,
                    TransactionTemplate transaction, Clock clock) {
        this.accounts = accounts;
        this.keycloakUsers = keycloakUsers;
        this.events = events;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** Refused, with nothing changed, when another module cannot let the account go (see {@link AccountDeleted}). */
    public void delete(CurrentAccount current, boolean removeNames) {
        transaction.executeWithoutResult(status -> {
            Account account = accounts.findLocked(current.id())
                    .filter(found -> !found.isDeleted())
                    .orElseThrow(() -> new DomainException(AccountErrorCode.ACCOUNT_DELETED));
            events.publishEvent(new AccountDeleted(current.id(), removeNames));
            account.delete(Instant.now(clock));
        });
        log.info("Account {} deleted", current.id());
        removeIdentity(current.id());
    }

    /** Users still to be removed from Keycloak, each on its own: one's failure does not stop the others. */
    void removeRemainingIdentities() {
        accounts.findIdsWithIdentityToRemove().forEach(this::removeIdentity);
    }

    /** Outside any transaction: Keycloak's answer may take seconds. */
    private void removeIdentity(UUID accountId) {
        try {
            keycloakUsers.delete(accounts.findById(accountId).orElseThrow().getKeycloakSub());
            transaction.executeWithoutResult(status ->
                    accounts.findLocked(accountId).orElseThrow().identityRemoved(Instant.now(clock)));
        } catch (RuntimeException e) {
            log.warn("The Keycloak user of deleted account {} is not removed yet, to be repeated: {}", accountId,
                    e.toString());
        }
    }
}
