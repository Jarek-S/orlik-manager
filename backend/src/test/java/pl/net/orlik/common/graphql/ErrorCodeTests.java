package pl.net.orlik.common.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;

/** What clients get for each kind of error: always {@code extensions.code}, never internal details. */
@IntegrationTest
class ErrorCodeTests {

    @Autowired
    HttpGraphQlTester graphQl;

    private HttpGraphQlTester user;

    @BeforeEach
    void signIn() {
        user = graphQl.mutate()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.token("errors-user", "errors@example.com"))
                .build();
    }

    @Test
    void domainExceptionGivesItsCode() {
        failWith("DOMAIN").satisfy(errors -> {
            assertThat(errors).singleElement().satisfies(error -> {
                assertThat(error.getExtensions()).containsEntry("code", "NOT_FOUND");
                assertThat(error.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
                assertThat(error.getPath()).isEqualTo("failWith");
            });
        });
    }

    @Test
    void moduleCodeWithParametersForTheTranslatedMessage() {
        failWith("DOMAIN_WITH_PARAMETERS").satisfy(errors -> assertThat(errors).singleElement().satisfies(error -> {
            assertThat(error.getExtensions())
                    .containsEntry("code", "TEAM_SIZE_EXCEEDED")
                    .containsEntry("parameters", Map.of("max", 11));
            assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
        }));
    }

    @Test
    void accessDeniedHidesTheReason() {
        failWith("ACCESS_DENIED").satisfy(errors -> assertThat(errors).singleElement().satisfies(error -> {
            assertThat(error.getExtensions()).containsEntry("code", "ACCESS_DENIED");
            assertThat(error.getErrorType()).isEqualTo(ErrorType.FORBIDDEN);
            assertThat(error.getMessage()).doesNotContain("group 42");
        }));
    }

    @Test
    void optimisticLockingIsAConcurrentModification() {
        failWith("CONCURRENT_MODIFICATION").satisfy(errors -> assertThat(errors).singleElement().satisfies(error -> {
            assertThat(error.getExtensions()).containsEntry("code", "CONCURRENT_MODIFICATION");
            assertThat(error.getMessage()).doesNotContain("version 3");
        }));
    }

    @Test
    void unexpectedExceptionIsAnInternalErrorWithoutDetails() {
        failWith("UNEXPECTED").satisfy(errors -> assertThat(errors).singleElement().satisfies(error -> {
            assertThat(error.getExtensions()).containsEntry("code", "INTERNAL_ERROR");
            assertThat(error.getErrorType()).isEqualTo(ErrorType.INTERNAL_ERROR);
            assertThat(error.getMessage()).doesNotContain("secret");
        }));
    }

    @Test
    void queryNotMatchingTheSchemaIsAnInvalidRequest() {
        user.documentName("unknownField").execute().errors().satisfy(errors ->
                assertThat(errors).singleElement().satisfies(error -> {
                    assertThat(error.getExtensions()).containsEntry("code", "INVALID_REQUEST");
                    assertThat(error.getMessage()).contains("password");
                }));
    }

    @Test
    void invalidArgumentValueIsAnInvalidRequest() {
        failWith("NO_SUCH_FAILURE").satisfy(errors -> assertThat(errors).singleElement().satisfies(error ->
                assertThat(error.getExtensions()).containsEntry("code", "INVALID_REQUEST")));
    }

    private org.springframework.graphql.test.tester.GraphQlTester.Errors failWith(String failure) {
        return user.documentName("failWith").variable("failure", failure).execute().errors();
    }
}
