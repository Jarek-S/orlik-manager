package pl.net.orlik.common;

import java.util.Objects;

/**
 * A browser without an account, known by its cookie ({@code orlik_browser}): only the SHA-256 of the cookie's value
 * is kept, so the database cannot be used to act as that browser.
 *
 * @param hash 64 hex characters, as stored in {@code browser_hash} columns
 */
public record BrowserId(String hash) {

    public BrowserId {
        Objects.requireNonNull(hash);
        if (!hash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Not a SHA-256 hex hash");
        }
    }

    public static BrowserId ofToken(String token) {
        return new BrowserId(SecureTokens.sha256(token));
    }
}
