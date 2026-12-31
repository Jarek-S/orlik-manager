package pl.net.orlik.account.internal;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.AccountErrorCode;
import pl.net.orlik.account.Accounts;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.DomainException;

@Component
class ActiveAccounts implements Accounts {

    private final AccountRepository accounts;

    ActiveAccounts(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireActive(CurrentAccount account) {
        if (accounts.findForUse(account.id()).filter(found -> !found.isDeleted()).isEmpty()) {
            throw new DomainException(AccountErrorCode.ACCOUNT_DELETED);
        }
    }
}
