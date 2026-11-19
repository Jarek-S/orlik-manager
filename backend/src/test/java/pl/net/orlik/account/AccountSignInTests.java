package pl.net.orlik.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;

/** The account is created on the first authenticated request; operators come from {@code orlik.operators}. */
@IntegrationTest
class AccountSignInTests {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    void firstRequestCreatesTheAccountAndLaterOnesReuseIt() {
        request(TestTokens.token("first-request-user", "first@example.com"));
        request(TestTokens.token("first-request-user", "first@example.com"));

        assertThat(countAccounts("first-request-user")).isEqualTo(1);
        Map<String, Object> account = account("first-request-user");
        assertThat(account).containsEntry("email", "first@example.com")
                .containsEntry("email_verified", true)
                .containsEntry("platform_role", null);
        assertThat(account.get("id").toString().charAt(14)).as("UUID version").isEqualTo('7');
    }

    @Test
    void signInRefreshesEmailAndLastLogin() {
        Instant earlier = Instant.now().minusSeconds(7200);
        request(TestTokens.token("changing-user", "old@example.com",
                claims -> claims.claim("auth_time", earlier.getEpochSecond())));
        request(TestTokens.token("changing-user", "new@example.com",
                claims -> claims.claim("email_verified", false)));

        Map<String, Object> account = account("changing-user");
        assertThat(account).containsEntry("email", "new@example.com").containsEntry("email_verified", false);
        assertThat(((java.sql.Timestamp) account.get("last_login_at")).toInstant())
                .isAfter(earlier.plusSeconds(3600));
    }

    @Test
    void operatorBySub() {
        request(TestTokens.token("operator-sub", "someone@example.com"));

        assertThat(account("operator-sub")).containsEntry("platform_role", "OPERATOR");
    }

    @Test
    void operatorByVerifiedEmail() {
        request(TestTokens.token("boss-verified", "Boss@Example.com"));

        assertThat(account("boss-verified")).containsEntry("platform_role", "OPERATOR");
    }

    @Test
    void unverifiedEmailDoesNotMakeAnOperator() {
        request(TestTokens.token("boss-unverified", "boss@example.com",
                claims -> claims.claim("email_verified", false)));

        assertThat(account("boss-unverified")).containsEntry("platform_role", null);
    }

    private void request(String token) {
        // No endpoint yet — the account is created during authentication, before the 404
        assertThat(mvc.get().uri("/no-such-endpoint").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatus(404);
    }

    private int countAccounts(String sub) {
        return jdbc.sql("SELECT count(*) FROM account WHERE keycloak_sub = ?").param(sub).query(Integer.class).single();
    }

    private Map<String, Object> account(String sub) {
        return jdbc.sql("SELECT * FROM account WHERE keycloak_sub = ?").param(sub).query().singleRow();
    }
}
