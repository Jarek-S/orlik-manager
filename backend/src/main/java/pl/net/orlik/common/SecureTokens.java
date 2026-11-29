package pl.net.orlik.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Random tokens for links and cookies, and their hashes for the database. A token with enough randomness cannot be
 * guessed, so a fast SHA-256 is enough (unlike passwords, which need a slow hash).
 */
public final class SecureTokens {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] BASE62 =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray();

    private SecureTokens() {
    }

    /** Letters and digits only — short and safe in an address; {@code length} 12 gives about 71 bits. */
    public static String base62(int length) {
        char[] token = new char[length];
        for (int i = 0; i < length; i++) {
            token[i] = BASE62[RANDOM.nextInt(BASE62.length)];
        }
        return new String(token);
    }

    /** {@code bytes} random bytes in URL-safe Base64 without padding (32 bytes = 256 bits, 43 characters). */
    public static String base64Url(int bytes) {
        byte[] token = new byte[bytes];
        RANDOM.nextBytes(token);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
    }

    /** SHA-256 of the token as 64 lowercase hex characters — what the database keeps instead of the token. */
    public static String sha256(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is part of every Java runtime", impossible);
        }
    }
}
