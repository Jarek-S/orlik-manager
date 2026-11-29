package pl.net.orlik.common.protection;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code orlik.turnstile}: the secret key of the site in Cloudflare ({@code .env}: TURNSTILE_SECRET_KEY). Locally
 * and in tests Cloudflare's public test secret, which accepts every token.
 */
@ConfigurationProperties("orlik.turnstile")
record TurnstileProperties(
        String secretKey,
        @DefaultValue("https://challenges.cloudflare.com/turnstile/v0/siteverify") URI verifyUrl) {
}
