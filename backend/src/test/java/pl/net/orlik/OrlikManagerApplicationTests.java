package pl.net.orlik;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Starts the whole application against a real PostgreSQL: Liquibase migrations and Hibernate schema validation. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OrlikManagerApplicationTests {

    @Test
    void contextLoads() {
    }
}
