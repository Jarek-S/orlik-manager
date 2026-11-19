package pl.net.orlik.account.internal;

import org.springframework.core.convert.converter.Converter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Turns a validated access token into the request's {@link AccountAuthentication}. */
@Component
class AccountAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final AccountRegistration registration;

    AccountAuthenticationConverter(AccountRegistration registration) {
        this.registration = registration;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        TokenIdentity identity = TokenIdentity.from(jwt);
        try {
            return new AccountAuthentication(registration.signIn(identity), jwt);
        } catch (DataIntegrityViolationException parallelFirstRequest) {
            // The account was just created by a parallel request of the same user
            return new AccountAuthentication(registration.signIn(identity), jwt);
        }
    }
}
