package pl.net.orlik.quicklist;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

/** The link preview messenger bots get at {@code /m/<token>}: Open Graph tags without JavaScript. */
@IntegrationTest
class QuickListPreviewTests {

    private static final String CREATE = """
            mutation($input: CreateQuickListInput!) { createQuickList(input: $input) { list { token } } }""";
    private static final String SIGN_UP = """
            mutation($input: SignUpForQuickListInput!) { signUpForQuickList(input: $input) { token } }""";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    void previewShowsThePlaceTheDateAndTheNumberOfPlacesButNoNames() {
        LocalDate date = LocalDate.now(PlatformTime.ZONE).plusDays(7);
        String token = createList("Orlik Słoneczna", 10);
        signUp(token, "Anna");

        MvcTestResult preview = preview(token, null);

        assertThat(preview).hasStatusOk().hasContentTypeCompatibleWith("text/html");
        assertThat(preview).hasHeader(HttpHeaders.CACHE_CONTROL, "max-age=60, public");
        String day = DateTimeFormatter.ofPattern("d MMMM", Locale.of("pl")).format(date);
        assertThat(preview).body().asString()
                .contains("<html lang=\"pl\">")
                .contains("<meta property=\"og:title\" content=\"Orlik Słoneczna — ")
                .contains(day + ", 20:00 · 10 miejsc\">")
                .contains("<meta property=\"og:description\" content=\"Lista graczy. Sprawdź, kto gra")
                .contains("<meta property=\"og:url\" content=\"http://localhost:4200/m/" + token + "\">")
                .contains("<meta property=\"og:image\" content=\"http://localhost:4200/images/og-image.jpg\">")
                .doesNotContain("Anna")
                .doesNotContain("<script");
    }

    @Test
    void previewSpeaksTheBotsLanguageWhenItSaysOne() {
        String token = createList("Orlik", 8);

        assertThat(preview(token, "en-US,en;q=0.9")).body().asString()
                .contains("<html lang=\"en\">")
                .contains(" · 8 places\">").contains("Player list. See who plays");
        assertThat(preview(token, "de")).body().asString()
                .contains(" · 8 Plätze\">").contains("Spielerliste. Sieh nach, wer spielt");
        assertThat(preview(token, "fr-FR")).body().asString()
                .contains(" · 8 miejsc\">").contains("Lista graczy. Sprawdź, kto gra");
    }

    @ParameterizedTest
    @CsvSource({ "1, 1 miejsce", "4, 4 miejsca", "5, 5 miejsc", "12, 12 miejsc", "14, 14 miejsc", "22, 22 miejsca",
            "25, 25 miejsc", "44, 44 miejsca" })
    void titleSaysThePlacesInTheRightPolishForm(int limit, String places) {
        assertThat(preview(createList("Orlik", limit), null)).body().asString().contains(" · " + places + "\">");
    }

    @Test
    void previewOfAFullListLooksLikeAnOpenOneAndTellsAClosedOne() {
        String token = createList("Orlik", 2);
        signUp(token, "Anna");
        signUp(token, "Jan");
        // The same as an open list: a messenger would keep "full" after places come free
        assertThat(preview(token, null)).body().asString()
                .contains(" · 2 miejsca\">").contains("Lista graczy. Sprawdź, kto gra");

        jdbc.sql("UPDATE match SET signups_closed = true WHERE id = "
                + "(SELECT match_id FROM quick_list_match m JOIN quick_list l ON l.id = m.quick_list_id "
                + "WHERE l.public_token = ?)").param(token).update();
        assertThat(preview(token, null)).body().asString().contains("Lista graczy: zapisy są zamknięte.");
    }

    @Test
    void organizerTextIsEscaped() {
        // The API refuses "<" and ">" now; a list from before that, or a way around the API, must not break the page
        String token = createList("Orlik", 10);
        jdbc.sql("UPDATE match SET venue_text = ? WHERE id = "
                + "(SELECT match_id FROM quick_list_match m JOIN quick_list l ON l.id = m.quick_list_id "
                + "WHERE l.public_token = ?)").params("<script>alert(1)</script> \"Orlik\"", token).update();

        assertThat(preview(token, null)).body().asString()
                .contains("&lt;script&gt;alert(1)&lt;/script&gt; &quot;Orlik&quot;")
                .doesNotContain("<script>");
    }

    @Test
    void expiredAndUnknownListsGetTheirOwnPreview() {
        jdbc.sql("INSERT INTO quick_list_expired VALUES ('Preview00001', now())").update();

        assertThat(preview("Preview00001", null)).hasStatusOk().body().asString()
                .contains("<meta property=\"og:title\" content=\"Ta lista wygasła\">");
        assertThat(preview("NoSuchList12", null)).hasStatus(HttpStatus.NOT_FOUND).body().asString()
                .contains("Nie ma takiej listy");
    }

    private MvcTestResult preview(String token, String acceptLanguage) {
        var request = mvc.get().uri("/m/{token}", token).header(HttpHeaders.USER_AGENT, "WhatsApp/2.24");
        if (acceptLanguage != null) {
            request = request.header(HttpHeaders.ACCEPT_LANGUAGE, acceptLanguage);
        }
        return request.exchange();
    }

    /** A limit below the API's minimum of 8 is set in the database afterwards, like a list created before it. */
    private String createList(String venue, int limit) {
        Map<String, Object> input = new HashMap<>();
        input.put("date", LocalDate.now(PlatformTime.ZONE).plusDays(7).toString());
        input.put("time", "20:00");
        input.put("venue", venue);
        input.put("signupLimit", Math.max(limit, 8));
        input.put("repeatsWeekly", false);
        input.put("humanCheck", TestHumanCheck.PASS);
        String token = new TestBrowser(mvc).execute(CREATE, Map.of("input", input)).withoutErrors()
                .read("$.data.createQuickList.list.token");
        if (limit < 8) {
            jdbc.sql("UPDATE match SET signup_limit = ? WHERE id = "
                    + "(SELECT match_id FROM quick_list_match m JOIN quick_list l ON l.id = m.quick_list_id "
                    + "WHERE l.public_token = ?)").params(limit, token).update();
        }
        return token;
    }

    private void signUp(String token, String name) {
        new TestBrowser(mvc).execute(SIGN_UP, Map.of("input",
                Map.of("token", token, "name", name, "humanCheck", TestHumanCheck.PASS))).withoutErrors();
    }
}
