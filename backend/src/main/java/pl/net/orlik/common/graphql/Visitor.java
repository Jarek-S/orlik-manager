package pl.net.orlik.common.graphql;

import java.util.Optional;
import pl.net.orlik.common.BrowserId;
import pl.net.orlik.common.SecureTokens;

/**
 * Who sends the GraphQL request, as far as the platform can tell without an account: the browser's cookie and the
 * client address. A controller gets it with {@code @ContextValue Visitor visitor}.
 * <p>
 * The cookie is created lazily: {@link #browser()} only reads it (e.g. to show "withdraw" at the browser's own
 * entries); {@link #identifyBrowser()} creates it when missing — call it only for an action the person asked for
 * (create a list, sign up), so merely looking at a page sets no cookie. Every identified request also renews the
 * cookie's lifetime ({@link VisitorInterceptor}).
 */
public final class Visitor {

    /** Key in the GraphQL context: {@code @ContextValue(name = Visitor.CONTEXT_KEY)}. */
    public static final String CONTEXT_KEY = "orlik.visitor";
    private static final int TOKEN_BYTES = 32;
    private static final String TOKEN_PATTERN = "[A-Za-z0-9_-]{43}";

    private final String address;
    private final boolean authenticated;
    private String token;
    private boolean identified;

    Visitor(String cookieToken, String address, boolean authenticated) {
        this.token = cookieToken != null && cookieToken.matches(TOKEN_PATTERN) ? cookieToken : null;
        this.address = address;
        this.authenticated = authenticated;
    }

    /** The browser from its cookie; empty for a browser that has not done anything here yet. */
    public synchronized Optional<BrowserId> browser() {
        return Optional.ofNullable(token).map(BrowserId::ofToken);
    }

    /** The browser, with a new cookie when it has none; the response (re)sends the cookie. */
    public synchronized BrowserId identifyBrowser() {
        if (token == null) {
            token = SecureTokens.base64Url(TOKEN_BYTES);
        }
        identified = true;
        return BrowserId.ofToken(token);
    }

    /** The client's IP address — for rate limits and the anti-bot check only, never stored. */
    public String address() {
        return address;
    }

    /** The request carries a (valid) access token. */
    public boolean authenticated() {
        return authenticated;
    }

    synchronized Optional<String> cookieToSend() {
        return identified ? Optional.of(token) : Optional.empty();
    }
}
