package pl.net.orlik.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;

/** Browsers may call the API only from the frontend's origin ({@code orlik.security.allowed-origins}). */
@IntegrationTest
class CorsTests {

    private static final String FRONTEND = "https://web.test";
    private static final String OTHER_SITE = "https://evil.test";
    private static final String ME = """
            {"query":"{ me { id } }"}""";

    @Autowired
    MockMvcTester mvc;

    @Test
    void preflightFromTheFrontendIsAllowed() {
        assertThat(preflight(FRONTEND))
                .hasStatusOk()
                .hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND)
                .doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS);
    }

    @Test
    void preflightFromAnotherSiteIsRejected() {
        assertThat(preflight(OTHER_SITE))
                .hasStatus(HttpStatus.FORBIDDEN)
                .doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    @Test
    void requestFromTheFrontendGetsTheResponse() {
        assertThat(query(FRONTEND))
                .hasStatusOk()
                .hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND);
    }

    @Test
    void requestFromAnotherSiteWithAValidTokenGetsNoData() {
        assertThat(query(OTHER_SITE))
                .hasStatus(HttpStatus.FORBIDDEN)
                .doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)
                .body().asString().doesNotContain("\"me\"");
    }

    @Test
    void requestWithoutOriginIsNotABrowserCallAndNeedsOnlyTheToken() {
        assertThat(mvc.post().uri("/graphql")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.token("cors-user", "cors@example.com"))
                .contentType(MediaType.APPLICATION_JSON).content(ME))
                .hasStatusOk();
    }

    private MvcTestResult preflight(String origin) {
        return mvc.options().uri("/graphql")
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type")
                .exchange();
    }

    private MvcTestResult query(String origin) {
        return mvc.post().uri("/graphql")
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.token("cors-user", "cors@example.com"))
                .contentType(MediaType.APPLICATION_JSON).content(ME)
                .exchange();
    }
}
