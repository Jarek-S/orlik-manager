package pl.net.orlik;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.graphql.test.autoconfigure.tester.AutoConfigureHttpGraphQlTester;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * The whole application against PostgreSQL from Testcontainers, with test tokens ({@link TestTokens}) from a fake issuer ({@link TestIssuer}).
 * {@code HttpGraphQlTester} goes through MockMvc (no server port), with the whole security filter chain.
 * The anti-bot check accepts {@link TestHumanCheck#PASS}.
 * All classes with this annotation share one Spring context — and so one database container per run.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureHttpGraphQlTester
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestIssuer.class, TestHumanCheck.class})
public @interface IntegrationTest {
}
