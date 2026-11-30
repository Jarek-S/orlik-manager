package pl.net.orlik.quicklist;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestBrowser;
import pl.net.orlik.TestHumanCheck;
import pl.net.orlik.common.PlatformTime;

/** The quick list through the API, as browsers without accounts use it (cookie {@code orlik_browser}). */
@IntegrationTest
class QuickListApiTests {

    private static final String LIST_FIELDS = """
            token repeatsWeekly organizer
            match { id date time startsAt venue signupLimit note signupsClosed
                    signups { id name status waitlistPosition mine } }""";
    private static final String CREATE = """
            mutation($input: CreateQuickListInput!) {
              createQuickList(input: $input) { organizerToken list { %s } }
            }""".formatted(LIST_FIELDS);
    private static final String QUICK_LIST = """
            query($token: String!) { quickList(token: $token) { %s } }""".formatted(LIST_FIELDS);
    private static final String SIGN_UP = """
            mutation($input: SignUpForQuickListInput!) { signUpForQuickList(input: $input) { %s } }"""
            .formatted(LIST_FIELDS);
    private static final String WITHDRAW = """
            mutation($token: String!, $signupId: UUID!) {
              withdrawFromQuickList(token: $token, signupId: $signupId) { %s }
            }""".formatted(LIST_FIELDS);
    private static final String CLAIM = """
            mutation($organizerToken: String!) { claimQuickList(organizerToken: $organizerToken) { %s } }"""
            .formatted(LIST_FIELDS);

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    void organizerCreatesAListAndGetsTwoLinksAndTheCookie() {
        TestBrowser organizer = browser();
        LocalDate date = LocalDate.now(PlatformTime.ZONE).plusDays(7);

        TestBrowser.Response created = organizer.execute(CREATE, Map.of("input", input(date, 10))).withoutErrors();

        String token = created.read("$.data.createQuickList.list.token");
        assertThat(token).matches("[0-9A-Za-z]{12}");
        assertThat(created.<String>read("$.data.createQuickList.organizerToken")).matches("[A-Za-z0-9_-]{43}");
        assertThat(created.<Boolean>read("$.data.createQuickList.list.organizer")).isTrue();
        assertThat(created.<String>read("$.data.createQuickList.list.match.date")).isEqualTo(date.toString());
        assertThat(created.<String>read("$.data.createQuickList.list.match.time")).isEqualTo("20:00:00");
        assertThat(created.<String>read("$.data.createQuickList.list.match.venue")).isEqualTo("Orlik Słoneczna");
        assertThat(created.setCookie())
                .startsWith(TestBrowser.COOKIE + "=")
                .contains("Path=/graphql", "HttpOnly", "Secure", "SameSite=Lax", "Max-Age=34560000");

        assertThat(organizer.execute(QUICK_LIST, Map.of("token", token)).<Boolean>read("$.data.quickList.organizer"))
                .isTrue();
        assertThat(browser().execute(QUICK_LIST, Map.of("token", token)).<Boolean>read("$.data.quickList.organizer"))
                .isFalse();
    }

    @Test
    void organizerWhoPlaysIsTheFirstEntryAndMayWithdrawIt() {
        TestBrowser organizer = browser();
        Map<String, Object> input = input(LocalDate.now(PlatformTime.ZONE).plusDays(7), 2);
        input.put("organizerName", " Marek ");

        TestBrowser.Response created = organizer.execute(CREATE, Map.of("input", input)).withoutErrors();

        assertThat(created.<List<String>>read("$.data.createQuickList.list.match.signups[*].name"))
                .containsExactly("Marek");
        assertThat(created.<List<Boolean>>read("$.data.createQuickList.list.match.signups[*].mine"))
                .containsExactly(true);
        String token = created.read("$.data.createQuickList.list.token");
        String entry = created.read("$.data.createQuickList.list.match.signups[0].id");
        assertThat(organizer.execute(WITHDRAW, Map.of("token", token, "signupId", entry))
                .<List<String>>read("$.data.withdrawFromQuickList.match.signups[*].name")).isEmpty();
    }

    @Test
    void organizerWhoDoesNotPlayLeavesTheListEmpty() {
        Map<String, Object> input = input(LocalDate.now(PlatformTime.ZONE).plusDays(7), 2);
        input.put("organizerName", "  ");

        assertThat(browser().execute(CREATE, Map.of("input", input)).withoutErrors()
                .<List<Object>>read("$.data.createQuickList.list.match.signups")).isEmpty();
    }

    @Test
    void lookingAtAListSetsNoCookie() {
        String token = createList(10).token();
        TestBrowser player = browser();

        TestBrowser.Response response = player.execute(QUICK_LIST, Map.of("token", token)).withoutErrors();

        assertThat(response.setCookie()).isNull();
        assertThat(player.hasCookie()).isFalse();
    }

    @Test
    void playersBeyondTheLimitWaitAndMoveUpWhenSomeoneWithdraws() {
        String token = createList(2).token();
        TestBrowser anna = browser();
        TestBrowser jan = browser();
        TestBrowser ola = browser();

        signUp(anna, token, "Anna");
        signUp(jan, token, "Jan");
        TestBrowser.Response afterOla = signUp(ola, token, "Ola");

        assertThat(afterOla.<List<String>>read("$.data.signUpForQuickList.match.signups[*].status"))
                .containsExactly("CONFIRMED", "CONFIRMED", "WAITLIST");
        assertThat(afterOla.<Integer>read("$.data.signUpForQuickList.match.signups[2].waitlistPosition"))
                .isEqualTo(1);
        assertThat(afterOla.<List<Boolean>>read("$.data.signUpForQuickList.match.signups[*].mine"))
                .containsExactly(false, false, true);

        String annaEntry = signupId(anna.execute(QUICK_LIST, Map.of("token", token)), "Anna");
        TestBrowser.Response afterWithdrawal = anna.execute(WITHDRAW, Map.of("token", token, "signupId", annaEntry))
                .withoutErrors();

        assertThat(afterWithdrawal.<List<String>>read("$.data.withdrawFromQuickList.match.signups[*].name"))
                .containsExactly("Jan", "Ola");
        assertThat(afterWithdrawal.<List<String>>read("$.data.withdrawFromQuickList.match.signups[*].status"))
                .containsExactly("CONFIRMED", "CONFIRMED");
    }

    @Test
    void onlyTheBrowserThatSignedUpMayWithdraw() {
        String token = createList(10).token();
        TestBrowser anna = browser();
        String entry = signupId(signUp(anna, token, "Anna"), "Anna");

        TestBrowser stranger = browser();
        signUp(stranger, token, "Obcy");

        assertThat(stranger.execute(WITHDRAW, Map.of("token", token, "signupId", entry)).errorCode())
                .isEqualTo("ACCESS_DENIED");
        assertThat(browser().execute(WITHDRAW, Map.of("token", token, "signupId", entry)).errorCode())
                .isEqualTo("ACCESS_DENIED");
    }

    @Test
    void oneBrowserAddsAtMostThreeEntries() {
        String token = createList(10).token();
        TestBrowser friends = browser();
        signUp(friends, token, "Marek");
        signUp(friends, token, "Kolega Marka");
        signUp(friends, token, "Drugi kolega");

        TestBrowser.Response fourth = friends.execute(SIGN_UP, Map.of("input", signUpInput(token, "Trzeci")));

        assertThat(fourth.errorCode()).isEqualTo("BROWSER_SIGNUP_LIMIT");
        assertThat(fourth.<Integer>read("$.errors[0].extensions.parameters.max")).isEqualTo(3);
    }

    @Test
    void organizerLinkMakesAnotherBrowserAnOrganizer() {
        Created list = createList(10);
        TestBrowser coOrganizer = browser();

        TestBrowser.Response claimed = coOrganizer.execute(CLAIM, Map.of("organizerToken", list.organizerToken()))
                .withoutErrors();

        assertThat(claimed.<Boolean>read("$.data.claimQuickList.organizer")).isTrue();
        assertThat(claimed.<String>read("$.data.claimQuickList.token")).isEqualTo(list.token());
        assertThat(coOrganizer.execute(QUICK_LIST, Map.of("token", list.token()))
                .<Boolean>read("$.data.quickList.organizer")).isTrue();
    }

    @Test
    void wrongOrganizerLinkIsRefused() {
        assertThat(browser().execute(CLAIM, Map.of("organizerToken", "x".repeat(43))).errorCode())
                .isEqualTo("ORGANIZER_LINK_INVALID");
    }

    @Test
    void unknownAndExpiredListsAreTold() {
        assertThat(browser().execute(QUICK_LIST, Map.of("token", "NoSuchList12")).errorCode())
                .isEqualTo("NOT_FOUND");
        assertThat(browser().execute(QUICK_LIST, Map.of("token", "../etc")).errorCode()).isEqualTo("NOT_FOUND");

        jdbc.sql("INSERT INTO quick_list_expired (public_token, expired_at) VALUES ('Expired00001', now())").update();
        assertThat(browser().execute(QUICK_LIST, Map.of("token", "Expired00001")).errorCode())
                .isEqualTo("QUICK_LIST_EXPIRED");
    }

    @Test
    void failedAntiBotCheckCreatesNothing() {
        Map<String, Object> input = input(LocalDate.now(PlatformTime.ZONE).plusDays(3), 10);
        input.put("humanCheck", "bot");
        TestBrowser bot = browser();

        assertThat(bot.execute(CREATE, Map.of("input", input)).errorCode()).isEqualTo("HUMAN_CHECK_FAILED");
        assertThat(bot.hasCookie()).isFalse();

        String token = createList(10).token();
        Map<String, Object> signUp = signUpInput(token, "Bot");
        signUp.put("humanCheck", "bot");
        assertThat(bot.execute(SIGN_UP, Map.of("input", signUp)).errorCode()).isEqualTo("HUMAN_CHECK_FAILED");
    }

    @Test
    void invalidInputIsRefused() {
        LocalDate date = LocalDate.now(PlatformTime.ZONE).plusDays(3);
        Map<String, Object> tooSmall = input(date, 1);
        Map<String, Object> longVenue = input(date, 10);
        longVenue.put("venue", "x".repeat(121));

        assertThat(browser().execute(CREATE, Map.of("input", tooSmall)).errorCode()).isEqualTo("INVALID_INPUT");
        assertThat(browser().execute(CREATE, Map.of("input", longVenue)).errorCode()).isEqualTo("INVALID_INPUT");
        Map<String, Object> longOrganizerName = input(date, 10);
        longOrganizerName.put("organizerName", "x".repeat(41));
        assertThat(browser().execute(CREATE, Map.of("input", longOrganizerName)).errorCode())
                .isEqualTo("INVALID_INPUT");

        String token = createList(10).token();
        assertThat(browser().execute(SIGN_UP, Map.of("input", signUpInput(token, " "))).errorCode())
                .isEqualTo("INVALID_INPUT");
        assertThat(browser().execute(SIGN_UP, Map.of("input", signUpInput(token, "x".repeat(41)))).errorCode())
                .isEqualTo("INVALID_INPUT");
    }

    @Test
    void matchMustBeInTheFutureAndWithinAYear() {
        TestBrowser organizer = browser();
        LocalDate today = LocalDate.now(PlatformTime.ZONE);

        assertThat(organizer.execute(CREATE, Map.of("input", input(today.minusDays(1), 10))).errorCode())
                .isEqualTo("MATCH_DATE_OUT_OF_RANGE");
        assertThat(organizer.execute(CREATE, Map.of("input", input(today.plusDays(400), 10))).errorCode())
                .isEqualTo("MATCH_DATE_OUT_OF_RANGE");
    }

    private record Created(String token, String organizerToken) {
    }

    private Created createList(int limit) {
        TestBrowser.Response created = browser()
                .execute(CREATE, Map.of("input", input(LocalDate.now(PlatformTime.ZONE).plusDays(7), limit)))
                .withoutErrors();
        return new Created(created.read("$.data.createQuickList.list.token"),
                created.read("$.data.createQuickList.organizerToken"));
    }

    private static TestBrowser.Response signUp(TestBrowser browser, String token, String name) {
        return browser.execute(SIGN_UP, Map.of("input", signUpInput(token, name))).withoutErrors();
    }

    private static String signupId(TestBrowser.Response response, String name) {
        List<String> ids = response.read("$.data.*.match.signups[?(@.name == '" + name + "')].id");
        assertThat(ids).hasSize(1);
        return ids.getFirst();
    }

    private TestBrowser browser() {
        return new TestBrowser(mvc);
    }

    private static Map<String, Object> input(LocalDate date, int limit) {
        Map<String, Object> input = new HashMap<>();
        input.put("date", date.toString());
        input.put("time", "20:00");
        input.put("venue", "Orlik Słoneczna");
        input.put("signupLimit", limit);
        input.put("note", "Zbiórka 19:50");
        input.put("repeatsWeekly", true);
        input.put("humanCheck", TestHumanCheck.PASS);
        return input;
    }

    private static Map<String, Object> signUpInput(String token, String name) {
        Map<String, Object> input = new HashMap<>();
        input.put("token", token);
        input.put("name", name);
        input.put("humanCheck", TestHumanCheck.PASS);
        return input;
    }
}
