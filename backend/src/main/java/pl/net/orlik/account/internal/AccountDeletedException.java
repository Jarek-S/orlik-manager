package pl.net.orlik.account.internal;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.BearerTokenErrors;

/** A valid token of a user who has deleted their account; it must not create the account anew. */
class AccountDeletedException extends OAuth2AuthenticationException {

    AccountDeletedException() {
        super(BearerTokenErrors.invalidToken("The account has been deleted"));
    }
}
