package pl.net.orlik.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;

/** GraphQL {@code me}: the signed-in user's account (document {@code graphql-test/me.graphql}). */
@IntegrationTest
class MeQueryTests {

    @Autowired
    HttpGraphQlTester graphQl;

    @Test
    void returnsTheSignedInAccount() {
        HttpGraphQlTester anna = as(TestTokens.token("me-anna", "anna.me@example.com"));

        UUID id = anna.documentName("me").execute()
                .path("me.email").entity(String.class).isEqualTo("anna.me@example.com")
                .path("me.emailVerified").entity(Boolean.class).isEqualTo(true)
                .path("me.operator").entity(Boolean.class).isEqualTo(false)
                .path("me.id").entity(UUID.class).get();

        assertThat(id.version()).isEqualTo(7);
        anna.documentName("me").execute().path("me.id").entity(UUID.class).isEqualTo(id);
    }

    @Test
    void otherUserGetsTheirOwnAccount() {
        UUID first = as(TestTokens.token("me-first", "first.me@example.com"))
                .documentName("me").execute().path("me.id").entity(UUID.class).get();
        UUID second = as(TestTokens.token("me-second", "second.me@example.com"))
                .documentName("me").execute().path("me.id").entity(UUID.class).get();

        assertThat(second).isNotEqualTo(first);
    }

    @Test
    void operatorIsMarked() {
        as(TestTokens.token("operator-sub", "op@example.com"))
                .documentName("me").execute()
                .path("me.operator").entity(Boolean.class).isEqualTo(true);
    }

    @Test
    void requestWithoutTokenGetsNoAccount() {
        // me is non-null (Account!), so the error nulls the whole data
        graphQl.documentName("me").execute().errors().satisfy(errors -> assertThat(errors).singleElement()
                .satisfies(error -> {
                    assertThat(error.getExtensions()).containsEntry("code", "UNAUTHENTICATED");
                    assertThat(error.getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);
                }));
    }

    private HttpGraphQlTester as(String token) {
        return graphQl.mutate().header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build();
    }
}
