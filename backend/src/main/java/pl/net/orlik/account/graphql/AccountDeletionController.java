package pl.net.orlik.account.graphql;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.account.internal.AccountDeletion;

@Controller
class AccountDeletionController {

    private final AccountDeletion deletion;

    AccountDeletionController(AccountDeletion deletion) {
        this.deletion = deletion;
    }

    @MutationMapping
    boolean deleteAccount(@Argument boolean removeNames, @AuthenticationPrincipal CurrentAccount account) {
        deletion.delete(account, removeNames);
        return true;
    }
}
