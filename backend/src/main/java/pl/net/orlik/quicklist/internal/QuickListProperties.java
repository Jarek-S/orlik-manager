package pl.net.orlik.quicklist.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import pl.net.orlik.common.protection.RateLimit;

/**
 * {@code orlik.quick-list}: how many lists and entries one address may create (in memory, per backend instance).
 *
 * @param createLimit creating lists
 * @param signUpLimit signing up (one person often adds friends: up to 3 per list)
 */
@ConfigurationProperties("orlik.quick-list")
public record QuickListProperties(RateLimit createLimit, RateLimit signUpLimit) {
}
