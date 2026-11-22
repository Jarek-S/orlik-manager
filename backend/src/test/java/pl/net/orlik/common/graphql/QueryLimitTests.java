package pl.net.orlik.common.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;

/** Limits from application.yml ({@code orlik.graphql}) and introspection switched off. */
@IntegrationTest
class QueryLimitTests {

    @Autowired
    HttpGraphQlTester graphQl;

    private HttpGraphQlTester user;

    @BeforeEach
    void signIn() {
        user = graphQl.mutate()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.token("limits-user", "limits@example.com"))
                .build();
    }

    @Test
    void queryAtTheDepthLimitRuns() {
        user.documentName("depthAtLimit").execute()
                .path("testNode.child.child.child.child.child.child.child.child.level").entity(Integer.class)
                .isEqualTo(9);
    }

    @Test
    void deeperQueryIsRejectedBeforeItRuns() {
        user.documentName("depthOverLimit").execute().errors().satisfy(errors ->
                assertThat(errors).singleElement().satisfies(error -> assertThat(error.getExtensions())
                        .containsEntry("code", "QUERY_TOO_COMPLEX")
                        .containsEntry("parameters", Map.of("limit", "depth", "max", 10))))
                .path("testNode").pathDoesNotExist();
    }

    @Test
    void queryWithTooManyFieldsIsRejected() {
        user.documentName("complexityOverLimit").execute().errors().satisfy(errors ->
                assertThat(errors).singleElement().satisfies(error -> assertThat(error.getExtensions())
                        .containsEntry("code", "QUERY_TOO_COMPLEX")
                        .containsEntry("parameters", Map.of("limit", "complexity", "max", 200))));
    }

    @Test
    void introspectionIsOff() {
        user.documentName("introspection").execute().errors().satisfy(errors ->
                assertThat(errors).isNotEmpty().allSatisfy(error ->
                        assertThat(error.getExtensions()).containsEntry("code", "INVALID_REQUEST")));
    }

    @Test
    void typenameStillWorks() {
        user.documentName("typename").execute()
                .path("me.__typename").entity(String.class).isEqualTo("Account");
    }
}
