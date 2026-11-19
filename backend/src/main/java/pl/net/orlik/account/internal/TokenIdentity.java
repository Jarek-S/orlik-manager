package pl.net.orlik.account.internal;

import java.time.Instant;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * The only token claims the platform uses.
 *
 * @param loginAt when the user signed in: {@code auth_time}, or {@code iat} when the token has no {@code auth_time}
 */
record TokenIdentity(String sub, String email, boolean emailVerified, Instant loginAt) {

    static TokenIdentity from(Jwt jwt) {
        Instant authTime = jwt.getClaimAsInstant("auth_time");
        return new TokenIdentity(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")),
                authTime != null ? authTime : jwt.getIssuedAt());
    }
}
