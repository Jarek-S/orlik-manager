package pl.net.orlik.quicklist;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestBrowser;
import pl.net.orlik.TestHumanCheck;
import pl.net.orlik.common.PlatformTime;

/** The manifest of one list at {@code /m/<token>/manifest.webmanifest}: its icon on a home screen opens the list. */
@IntegrationTest
class QuickListManifestTests {

    private static final String CREATE = """
            mutation($input: CreateQuickListInput!) { createQuickList(input: $input) { list { token } } }""";
    private static final String SIGN_UP = """
            mutation($input: SignUpForQuickListInput!) { signUpForQuickList(input: $input) { token } }""";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    void manifestOpensTheListAndIsNamedAfterThePlace() {
        String token = createList();
        new TestBrowser(mvc).execute(SIGN_UP, Map.of("input",
                Map.of("token", token, "name", "Anna", "humanCheck", TestHumanCheck.PASS))).withoutErrors();

        MvcTestResult manifest = manifest(token);

        assertThat(manifest).hasStatusOk().hasContentTypeCompatibleWith("application/manifest+json");
        assertThat(manifest).hasHeader(HttpHeaders.CACHE_CONTROL, "max-age=3600, public");
        assertThat(manifest).bodyJson().extractingPath("$.id").isEqualTo("/m/" + token);
        assertThat(manifest).bodyJson().extractingPath("$.start_url").isEqualTo("/m/" + token);
        assertThat(manifest).bodyJson().extractingPath("$.scope").isEqualTo("/");
        assertThat(manifest).bodyJson().extractingPath("$.name").isEqualTo("Orlik Słoneczna — Orlik");
        assertThat(manifest).bodyJson().extractingPath("$.short_name").isEqualTo("Orlik Słoneczna");
        assertThat(manifest).bodyJson().extractingPath("$.display").isEqualTo("standalone");
        assertThat(manifest).bodyJson().extractingPath("$.icons[*].src").asArray()
                .contains("/icons/icon-192.png", "/icons/icon-maskable-512.png");
        assertThat(manifest).body().asString().doesNotContain("Anna");
    }

    @Test
    void unknownAndExpiredListsHaveNoManifest() {
        jdbc.sql("INSERT INTO quick_list_expired VALUES ('Manifest0001', now())").update();

        assertThat(manifest("Manifest0001")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(manifest("NoSuchList12")).hasStatus(HttpStatus.NOT_FOUND);
    }

    private MvcTestResult manifest(String token) {
        return mvc.get().uri("/m/{token}/manifest.webmanifest", token).exchange();
    }

    private String createList() {
        Map<String, Object> input = new HashMap<>();
        input.put("date", LocalDate.now(PlatformTime.ZONE).plusDays(7).toString());
        input.put("time", "20:00");
        input.put("venue", "Orlik Słoneczna");
        input.put("signupLimit", 10);
        input.put("repeatsWeekly", false);
        input.put("humanCheck", TestHumanCheck.PASS);
        return new TestBrowser(mvc).execute(CREATE, Map.of("input", input)).withoutErrors()
                .read("$.data.createQuickList.list.token");
    }
}
