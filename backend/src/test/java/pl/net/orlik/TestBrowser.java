package pl.net.orlik;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

/**
 * A browser without an account for API tests: sends GraphQL over MockMvc and keeps the {@code orlik_browser}
 * cookie between requests, like a real browser. A new instance is a new browser.
 */
public final class TestBrowser {

    public static final String COOKIE = "orlik_browser";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final MockMvcTester mvc;
    private String cookie;

    public TestBrowser(MockMvcTester mvc) {
        this.mvc = mvc;
    }

    public Response execute(String document, Map<String, Object> variables) {
        var request = mvc.post().uri("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(Map.of("query", document, "variables", variables)));
        if (cookie != null) {
            request.cookie(new Cookie(COOKIE, cookie));
        }
        MvcTestResult result = request.exchange();
        assertThat(result).hasStatusOk();
        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        if (setCookie != null && setCookie.startsWith(COOKIE + "=")) {
            cookie = setCookie.substring(COOKIE.length() + 1, setCookie.indexOf(';'));
        }
        try {
            return new Response(JsonPath.parse(result.getResponse().getContentAsString()), setCookie);
        } catch (java.io.UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public boolean hasCookie() {
        return cookie != null;
    }

    /** A GraphQL response; {@code setCookie} is the response's Set-Cookie header, if any. */
    public record Response(DocumentContext json, String setCookie) {

        public <T> T read(String path) {
            return json.read(path);
        }

        /** The code of the only error; fails when there is not exactly one. */
        public String errorCode() {
            List<Map<String, Object>> errors = json.read("$.errors");
            assertThat(errors).hasSize(1);
            @SuppressWarnings("unchecked")
            Map<String, Object> extensions = (Map<String, Object>) errors.getFirst().get("extensions");
            return (String) extensions.get("code");
        }

        public Response withoutErrors() {
            assertThat(json.<Object>read("$")).asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.MAP)
                    .doesNotContainKey("errors");
            return this;
        }
    }
}
