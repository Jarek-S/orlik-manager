package pl.net.orlik.common.graphql;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Map;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Puts the {@link Visitor} into the GraphQL context and, when a field identified the browser, sends its cookie:
 * {@code HttpOnly} (no script can read it), {@code Secure} (HTTPS only; browsers allow it on http://localhost),
 * {@code SameSite=Lax} (not sent with POSTs from other sites — CSRF), only for {@code /graphql}, 400 days (the
 * longest Chrome keeps a cookie), renewed on every use.
 * <p>
 * "Authenticated" here means the request has a bearer token: Spring Security has already rejected a request with
 * an invalid one (401) before GraphQL runs.
 */
@Component
class VisitorInterceptor implements WebGraphQlInterceptor {

    static final String COOKIE = "orlik_browser";
    private static final Duration COOKIE_LIFETIME = Duration.ofDays(400);

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        HttpCookie cookie = request.getCookies().getFirst(COOKIE);
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        Visitor visitor = new Visitor(cookie != null ? cookie.getValue() : null, address(request),
                authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7));
        request.configureExecutionInput((input, builder) ->
                builder.graphQLContext(Map.of(Visitor.CONTEXT_KEY, visitor)).build());
        return chain.next(request).doOnNext(response -> visitor.cookieToSend().ifPresent(token ->
                response.getResponseHeaders().add(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, token)
                        .httpOnly(true)
                        .secure(true)
                        .sameSite("Lax")
                        .path("/graphql")
                        .maxAge(COOKIE_LIFETIME)
                        .build()
                        .toString())));
    }

    /** With {@code server.forward-headers-strategy: native} the proxy's X-Forwarded-For is already applied. */
    private static String address(WebGraphQlRequest request) {
        InetSocketAddress remote = request.getRemoteAddress();
        return remote != null && remote.getAddress() != null ? remote.getAddress().getHostAddress() : "unknown";
    }
}
