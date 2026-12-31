package pl.net.orlik.account.internal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import pl.net.orlik.account.AccountErrorCode;

/**
 * HTTP 401 as usual for bearer tokens. For a deleted account also a body like that of a GraphQL error, with its code:
 * signing in again, which is what a client does about any other 401, will not help here.
 */
class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final String DELETED = """
            {"errors":[{"message":"%1$s","extensions":{"code":"%1$s"}}]}"""
            .formatted(AccountErrorCode.ACCOUNT_DELETED);

    private final AuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException, jakarta.servlet.ServletException {
        bearer.commence(request, response, exception);
        if (exception instanceof AccountDeletedException) {
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(DELETED);
        }
    }
}
