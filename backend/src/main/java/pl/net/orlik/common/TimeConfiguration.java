package pl.net.orlik.common;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The application's only source of the current time. Code takes {@link Clock} as a dependency and calls
 * {@code Instant.now(clock)}, never {@code Instant.now()} — so tests of deadlines and expiry control the time
 * (enforced by {@code ConventionTests}).
 */
@Configuration(proxyBeanMethods = false)
class TimeConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
