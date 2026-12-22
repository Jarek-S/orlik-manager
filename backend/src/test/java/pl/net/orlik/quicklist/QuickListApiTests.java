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
import pl.net.orlik.quicklist.internal.QuickListJobs;

/** The quick list through the API, as browsers without accounts use it (cookie {@code orlik_browser}). */
@IntegrationTest
class QuickListApiTests {

    private static final String LIST_FIELDS = """
            token repeatsWeekly organizer selector
            match { id date time startsAt venue signupLimit note signupsClosed lineupsPublished
                    teams { side name }
                    signups { id name status waitlistPosition mine team selector } }""";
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

    private static final String ADD = """
            mutation($token: String!, $name: String!) { addToQuickList(token: $token, name: $name) { %s } }"""
            .formatted(LIST_FIELDS);
    private static final String REMOVE = """
            mutation($token: String!, $signupId: UUID!) {
              removeFromQuickList(token: $token, signupId: $signupId) { %s }
            }""".formatted(LIST_FIELDS);
    private static final String UPDATE = """
            mutation($input: UpdateQuickListInput!) { updateQuickList(input: $input) { %s } }"""
            .formatted(LIST_FIELDS);
    private static final String CLOSE = """
            mutation($token: String!, $closed: Boolean!) {
              closeQuickListSignups(token: $token, closed: $closed) { %s }
            }""".formatted(LIST_FIELDS);
    private static final String RENEW = """
            mutation($token: String!) { renewQuickListOrganizerLink(token: $token) }""";
    private static final String ASSIGN = """
            mutation($token: String!, $signupId: UUID!, $side: TeamSide) {
              assignQuickListTeam(token: $token, signupId: $signupId, side: $side) { %s }
            }""".formatted(LIST_FIELDS);
    private static final String DRAW = """
            mutation($token: String!) { drawQuickListTeams(token: $token) { %s } }""".formatted(LIST_FIELDS);
    private static final String CLEAR = """
            mutation($token: String!) { clearQuickListTeams(token: $token) { %s } }""".formatted(LIST_FIELDS);
    private static final String RENAME = """
            mutation($token: String!, $side: TeamSide!, $name: String) {
              renameQuickListTeam(token: $token, side: $side, name: $name) { %s }
            }""".formatted(LIST_FIELDS);
    private static final String PUBLISH = """
            mutation($token: String!, $published: Boolean!) {
              publishQuickListLineups(token: $token, published: $published) { %s }
            }""".formatted(LIST_FIELDS);

    private static final String CHOOSE_SELECTOR = """
            mutation($token: String!, $signupId: UUID) {
              chooseQuickListSelector(token: $token, signupId: $signupId) { %s }
            }""".formatted(LIST_FIELDS);
    private static final String SELECTOR_LINK = """
            mutation($token: String!) { renewQuickListSelectorLink(token: $token) }""";
    private static final String CLAIM_SELECTOR = """
            mutation($selectorToken: String!) { claimQuickListSelector(selectorToken: $selectorToken) { %s } }"""
            .formatted(LIST_FIELDS);

    /**
     * The query of the CoachPad match notebook, word for word as its contract has it (szybka-lista.md, "Składy w
     * notatniku CoachPad"; CoachPad's dla-platformy.md): a change that breaks it breaks the notebook too.
     */
    private static final String COACHPAD = """
            query CoachPadQuickList($token: String!) {
              quickList(token: $token) {
                token
                match {
                  id
                  date
                  time
                  venue
                  lineupsPublished
                  teams { side name }
                  signups { id name status team }
                }
              }
            }""";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    QuickListJobs jobs;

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
        Map<String, Object> input = input(LocalDate.now(PlatformTime.ZONE).plusDays(7), 8);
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
        Map<String, Object> input = input(LocalDate.now(PlatformTime.ZONE).plusDays(7), 8);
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
    void aNameOnTheListOrTheWaitingListIsTakenUntilWithdrawn() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 1).token();
        TestBrowser jan = browser();
        String janEntry = signupId(signUp(jan, token, "Jan Kowalski"), "Jan Kowalski");
        signUp(browser(), token, "Ola");

        TestBrowser.Response again = browser().execute(SIGN_UP, Map.of("input", signUpInput(token, " jan  KOWALSKI ")));
        assertThat(again.errorCode()).isEqualTo("NAME_TAKEN");
        assertThat(again.<String>read("$.errors[0].extensions.parameters.name")).isEqualTo("jan KOWALSKI");
        assertThat(organizer.execute(ADD, Map.of("token", token, "name", "ola")).errorCode())
                .isEqualTo("NAME_TAKEN");

        jan.execute(WITHDRAW, Map.of("token", token, "signupId", janEntry)).withoutErrors();
        TestBrowser.Response added = organizer.execute(ADD, Map.of("token", token, "name", "Jan Kowalski"))
                .withoutErrors();
        assertThat(added.<List<String>>read("$.data.addToQuickList.match.signups[*].name"))
                .containsExactly("Ola", "Jan Kowalski");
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
    void organizerAddsPeopleByNameBeyondTheBrowserLimitAndRemovesAnyEntry() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 2).token();
        TestBrowser anna = browser();
        String annaEntry = signupId(signUp(anna, token, "Anna"), "Anna");
        for (String name : List.of("Kuba", "Piotr", "Staszek")) {
            organizer.execute(ADD, Map.of("token", token, "name", name)).withoutErrors();
        }
        TestBrowser.Response added = organizer.execute(ADD, Map.of("token", token, "name", " Tomek ")).withoutErrors();

        assertThat(added.<List<String>>read("$.data.addToQuickList.match.signups[*].name"))
                .containsExactly("Anna", "Kuba", "Piotr", "Staszek", "Tomek");
        assertThat(added.<List<String>>read("$.data.addToQuickList.match.signups[*].status"))
                .containsExactly("CONFIRMED", "CONFIRMED", "WAITLIST", "WAITLIST", "WAITLIST");
        assertThat(added.<List<Boolean>>read("$.data.addToQuickList.match.signups[*].mine"))
                .containsExactly(false, false, false, false, false);

        TestBrowser.Response removed = organizer.execute(REMOVE, Map.of("token", token, "signupId", annaEntry))
                .withoutErrors();
        assertThat(removed.<List<String>>read("$.data.removeFromQuickList.match.signups[*].name"))
                .containsExactly("Kuba", "Piotr", "Staszek", "Tomek");
        assertThat(removed.<List<String>>read("$.data.removeFromQuickList.match.signups[*].status"))
                .containsExactly("CONFIRMED", "CONFIRMED", "WAITLIST", "WAITLIST");
        assertThat(anna.execute(QUICK_LIST, Map.of("token", token))
                .<List<String>>read("$.data.quickList.match.signups[*].name")).doesNotContain("Anna");
    }

    @Test
    void onlyAnOrganizerUsesThePanel() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 10).token();
        TestBrowser player = browser();
        String entry = signupId(signUp(player, token, "Anna"), "Anna");

        for (TestBrowser outsider : List.of(player, browser())) {
            assertThat(outsider.execute(ADD, Map.of("token", token, "name", "Obcy")).errorCode())
                    .isEqualTo("ACCESS_DENIED");
            assertThat(outsider.execute(REMOVE, Map.of("token", token, "signupId", entry)).errorCode())
                    .isEqualTo("ACCESS_DENIED");
            assertThat(outsider.execute(UPDATE, Map.of("input", updateInput(token, 10))).errorCode())
                    .isEqualTo("ACCESS_DENIED");
            assertThat(outsider.execute(CLOSE, Map.of("token", token, "closed", true)).errorCode())
                    .isEqualTo("ACCESS_DENIED");
            assertThat(outsider.execute(RENEW, Map.of("token", token)).errorCode()).isEqualTo("ACCESS_DENIED");
            assertThat(outsider.execute(ASSIGN, Map.of("token", token, "signupId", entry, "side", "HOME"))
                    .errorCode()).isEqualTo("ACCESS_DENIED");
            assertThat(outsider.execute(DRAW, Map.of("token", token)).errorCode()).isEqualTo("ACCESS_DENIED");
            assertThat(outsider.execute(CLEAR, Map.of("token", token)).errorCode()).isEqualTo("ACCESS_DENIED");
            assertThat(outsider.execute(RENAME, Map.of("token", token, "side", "HOME", "name", "Obcy")).errorCode())
                    .isEqualTo("ACCESS_DENIED");
            assertThat(outsider.execute(PUBLISH, Map.of("token", token, "published", true)).errorCode())
                    .isEqualTo("ACCESS_DENIED");
        }
        assertThat(organizer.execute(QUICK_LIST, Map.of("token", token))
                .<List<String>>read("$.data.quickList.match.signups[*].name")).containsExactly("Anna");
    }

    @Test
    void organizerChangesTheDetailsAndTheLimitMovesPeople() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 9).token();
        List<String> names = List.of("Anna", "Jan", "Ola", "Piotr", "Kuba", "Tomek", "Bartek", "Marek", "Ewa",
                "Zosia");
        for (String name : names) {
            organizer.execute(ADD, Map.of("token", token, "name", name)).withoutErrors();
        }
        LocalDate later = LocalDate.now(PlatformTime.ZONE).plusDays(9);
        Map<String, Object> smaller = updateInput(token, 8);
        smaller.put("date", later.toString());
        smaller.put("time", "18:30");
        smaller.put("venue", " Orlik Leśna ");
        smaller.put("note", " ");
        smaller.put("repeatsWeekly", false);

        TestBrowser.Response updated = organizer.execute(UPDATE, Map.of("input", smaller)).withoutErrors();

        assertThat(updated.<Boolean>read("$.data.updateQuickList.repeatsWeekly")).isFalse();
        assertThat(updated.<String>read("$.data.updateQuickList.match.date")).isEqualTo(later.toString());
        assertThat(updated.<String>read("$.data.updateQuickList.match.time")).isEqualTo("18:30:00");
        assertThat(updated.<String>read("$.data.updateQuickList.match.venue")).isEqualTo("Orlik Leśna");
        assertThat(updated.<String>read("$.data.updateQuickList.match.note")).isNull();
        assertThat(updated.<List<String>>read("$.data.updateQuickList.match.signups[*].name"))
                .containsExactlyElementsOf(names);
        assertThat(updated.<List<String>>read("$.data.updateQuickList.match.signups[*].status"))
                .containsExactly("CONFIRMED", "CONFIRMED", "CONFIRMED", "CONFIRMED", "CONFIRMED", "CONFIRMED",
                        "CONFIRMED", "CONFIRMED", "WAITLIST", "WAITLIST");
        assertThat(updated.<List<Integer>>read("$.data.updateQuickList.match.signups[*].waitlistPosition"))
                .containsExactly(null, null, null, null, null, null, null, null, 1, 2);

        TestBrowser.Response bigger = organizer.execute(UPDATE, Map.of("input", updateInput(token, 10)))
                .withoutErrors();
        assertThat(bigger.<List<String>>read("$.data.updateQuickList.match.signups[*].status"))
                .containsOnly("CONFIRMED").hasSize(10);

        Map<String, Object> past = updateInput(token, 10);
        past.put("date", LocalDate.now(PlatformTime.ZONE).minusDays(1).toString());
        assertThat(organizer.execute(UPDATE, Map.of("input", past)).errorCode())
                .isEqualTo("MATCH_DATE_OUT_OF_RANGE");
        assertThat(organizer.execute(UPDATE, Map.of("input", updateInput(token, 51))).errorCode())
                .isEqualTo("INVALID_INPUT");
        assertThat(organizer.execute(UPDATE, Map.of("input", updateInput(token, 7))).errorCode())
                .isEqualTo("INVALID_INPUT");
        assertThat(organizer.execute(ADD, Map.of("token", token, "name", " ")).errorCode())
                .isEqualTo("INVALID_INPUT");
    }

    @Test
    void organizerPicksTheTeamsAndPlayersSeeThemOncePublished() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 3).token();
        TestBrowser anna = browser();
        String annaEntry = signupId(signUp(anna, token, "Anna"), "Anna");
        String janEntry = signupId(signUp(browser(), token, "Jan"), "Jan");
        signUp(browser(), token, "Ola");
        String piotrEntry = signupId(signUp(browser(), token, "Piotr"), "Piotr");

        // Teams are picked from who is on the list in the end: only after closing the sign-ups
        assertThat(organizer.execute(ASSIGN, Map.of("token", token, "signupId", annaEntry, "side", "HOME"))
                .errorCode()).isEqualTo("SIGNUPS_OPEN");
        assertThat(organizer.execute(DRAW, Map.of("token", token)).errorCode()).isEqualTo("SIGNUPS_OPEN");
        organizer.execute(CLOSE, Map.of("token", token, "closed", true)).withoutErrors();

        organizer.execute(ASSIGN, Map.of("token", token, "signupId", annaEntry, "side", "HOME")).withoutErrors();
        organizer.execute(ASSIGN, Map.of("token", token, "signupId", janEntry, "side", "AWAY")).withoutErrors();
        TestBrowser.Response renamed = organizer
                .execute(RENAME, Map.of("token", token, "side", "HOME", "name", " Biali ")).withoutErrors();

        assertThat(renamed.<List<String>>read("$.data.renameQuickListTeam.match.teams[*].side"))
                .containsExactly("HOME", "AWAY");
        assertThat(renamed.<List<String>>read("$.data.renameQuickListTeam.match.teams[*].name"))
                .containsExactly("Biali", null);
        assertThat(renamed.<List<String>>read("$.data.renameQuickListTeam.match.signups[*].team"))
                .containsExactly("HOME", "AWAY", null, null);
        assertThat(organizer.execute(ASSIGN, Map.of("token", token, "signupId", piotrEntry, "side", "HOME"))
                .errorCode()).isEqualTo("NOT_ON_THE_LIST");

        // Players see nothing of the teams until the organizer publishes them
        TestBrowser.Response hidden = anna.execute(QUICK_LIST, Map.of("token", token)).withoutErrors();
        assertThat(hidden.<Boolean>read("$.data.quickList.match.lineupsPublished")).isFalse();
        assertThat(hidden.<List<Object>>read("$.data.quickList.match.teams")).isEmpty();
        assertThat(hidden.<List<String>>read("$.data.quickList.match.signups[*].team"))
                .containsOnlyNulls().hasSize(4);

        organizer.execute(PUBLISH, Map.of("token", token, "published", true)).withoutErrors();
        // Moving to the other team and out of the teams; a withdrawal leaves the team, who moves up is in none
        organizer.execute(ASSIGN, Map.of("token", token, "signupId", janEntry, "side", "HOME")).withoutErrors();
        Map<String, Object> out = new HashMap<>(Map.of("token", token, "signupId", annaEntry));
        out.put("side", null);
        organizer.execute(ASSIGN, out).withoutErrors();
        organizer.execute(ASSIGN, Map.of("token", token, "signupId", annaEntry, "side", "AWAY")).withoutErrors();
        anna.execute(WITHDRAW, Map.of("token", token, "signupId", annaEntry)).withoutErrors();

        TestBrowser.Response published = browser().execute(QUICK_LIST, Map.of("token", token)).withoutErrors();
        assertThat(published.<Boolean>read("$.data.quickList.match.lineupsPublished")).isTrue();
        assertThat(published.<List<String>>read("$.data.quickList.match.teams[*].name"))
                .containsExactly("Biali", null);
        assertThat(published.<List<String>>read("$.data.quickList.match.signups[*].name"))
                .containsExactly("Jan", "Ola", "Piotr");
        assertThat(published.<List<String>>read("$.data.quickList.match.signups[*].team"))
                .containsExactly("HOME", null, null);

        organizer.execute(RENAME, Map.of("token", token, "side", "HOME", "name", " ")).withoutErrors();
        organizer.execute(PUBLISH, Map.of("token", token, "published", false)).withoutErrors();
        assertThat(browser().execute(QUICK_LIST, Map.of("token", token))
                .<List<Object>>read("$.data.quickList.match.teams")).isEmpty();
        assertThat(organizer.execute(QUICK_LIST, Map.of("token", token))
                .<List<String>>read("$.data.quickList.match.teams[*].name")).containsExactly(null, null);
        assertThat(organizer.execute(RENAME, Map.of("token", token, "side", "AWAY", "name", "x".repeat(31)))
                .errorCode()).isEqualTo("INVALID_INPUT");
    }

    @Test
    void drawSplitsTheListHalfAndHalfAndClearEmptiesTheTeams() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 5).token();
        for (String name : List.of("Anna", "Jan", "Ola", "Piotr", "Kuba", "Tomek")) {
            organizer.execute(ADD, Map.of("token", token, "name", name)).withoutErrors();
        }
        organizer.execute(CLOSE, Map.of("token", token, "closed", true)).withoutErrors();

        TestBrowser.Response drawn = organizer.execute(DRAW, Map.of("token", token)).withoutErrors();

        List<String> teams = drawn.read("$.data.drawQuickListTeams.match.signups[*].team");
        assertThat(teams.subList(0, 5)).containsOnly("HOME", "AWAY");
        assertThat(teams.stream().filter("HOME"::equals).count()).isEqualTo(3);
        assertThat(teams.get(5)).as("the waiting list plays in no team").isNull();

        assertThat(organizer.execute(CLEAR, Map.of("token", token)).withoutErrors()
                .<List<String>>read("$.data.clearQuickListTeams.match.signups[*].team")).containsOnlyNulls();
    }

    @Test
    void teamsArePickedAfterTheKickOffAndChangeAlsoAfterTheMatch() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 5).token();
        String annaEntry = signupId(organizer.execute(ADD, Map.of("token", token, "name", "Anna")).withoutErrors(),
                "Anna");
        String matchId = organizer.execute(QUICK_LIST, Map.of("token", token)).read("$.data.quickList.match.id");

        jdbc.sql("update match set starts_at = now() - interval '30 minutes' where id = ?::uuid")
                .param(matchId).update();
        organizer.execute(ASSIGN, Map.of("token", token, "signupId", annaEntry, "side", "HOME")).withoutErrors();

        jdbc.sql("update match set status = 'PLAYED' where id = ?::uuid").param(matchId).update();
        assertThat(organizer.execute(DRAW, Map.of("token", token)).withoutErrors()
                .<List<String>>read("$.data.drawQuickListTeams.match.signups[*].team")).containsExactly("HOME");
    }

    @Test
    void selectorPicksAndPublishesTheTeamsFromTheBrowserTheySignedUpWith() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 10).token();
        TestBrowser anna = browser();
        String annaEntry = signupId(signUp(anna, token, "Anna"), "Anna");
        TestBrowser jan = browser();
        String janEntry = signupId(signUp(jan, token, "Jan"), "Jan");

        // Only the organizer chooses; before that nobody but the organizer picks the teams
        assertThat(anna.execute(CHOOSE_SELECTOR, Map.of("token", token, "signupId", annaEntry)).errorCode())
                .isEqualTo("ACCESS_DENIED");
        TestBrowser.Response chosen = organizer
                .execute(CHOOSE_SELECTOR, Map.of("token", token, "signupId", annaEntry)).withoutErrors();
        assertThat(chosen.<List<Boolean>>read("$.data.chooseQuickListSelector.match.signups[*].selector"))
                .containsExactly(true, false);
        assertThat(chosen.<Boolean>read("$.data.chooseQuickListSelector.selector")).isFalse();

        TestBrowser.Response seenByAnna = anna.execute(QUICK_LIST, Map.of("token", token)).withoutErrors();
        assertThat(seenByAnna.<Boolean>read("$.data.quickList.selector")).isTrue();
        assertThat(seenByAnna.<Boolean>read("$.data.quickList.organizer")).isFalse();
        assertThat(jan.execute(QUICK_LIST, Map.of("token", token)).<Boolean>read("$.data.quickList.selector"))
                .isFalse();

        // The same rules as for the organizer: after closing the sign-ups
        assertThat(anna.execute(DRAW, Map.of("token", token)).errorCode()).isEqualTo("SIGNUPS_OPEN");
        organizer.execute(CLOSE, Map.of("token", token, "closed", true)).withoutErrors();
        anna.execute(ASSIGN, Map.of("token", token, "signupId", janEntry, "side", "AWAY")).withoutErrors();
        anna.execute(RENAME, Map.of("token", token, "side", "HOME", "name", "Biali")).withoutErrors();
        TestBrowser.Response assigned = anna
                .execute(ASSIGN, Map.of("token", token, "signupId", annaEntry, "side", "HOME")).withoutErrors();
        assertThat(assigned.<List<String>>read("$.data.assignQuickListTeam.match.signups[*].team"))
                .as("the selector sees the teams before they are published").containsExactly("HOME", "AWAY");
        assertThat(jan.execute(QUICK_LIST, Map.of("token", token))
                .<List<Object>>read("$.data.quickList.match.teams")).isEmpty();
        anna.execute(PUBLISH, Map.of("token", token, "published", true)).withoutErrors();
        assertThat(jan.execute(QUICK_LIST, Map.of("token", token))
                .<List<String>>read("$.data.quickList.match.signups[*].team")).containsExactly("HOME", "AWAY");

        // Nothing else of the organizer's
        assertThat(jan.execute(DRAW, Map.of("token", token)).errorCode()).isEqualTo("ACCESS_DENIED");
        assertThat(anna.execute(CLOSE, Map.of("token", token, "closed", false)).errorCode())
                .isEqualTo("ACCESS_DENIED");
        assertThat(anna.execute(REMOVE, Map.of("token", token, "signupId", janEntry)).errorCode())
                .isEqualTo("ACCESS_DENIED");
        assertThat(anna.execute(SELECTOR_LINK, Map.of("token", token)).errorCode()).isEqualTo("ACCESS_DENIED");

        // Another person takes the rights away
        organizer.execute(CHOOSE_SELECTOR, Map.of("token", token, "signupId", janEntry)).withoutErrors();
        assertThat(anna.execute(DRAW, Map.of("token", token)).errorCode()).isEqualTo("ACCESS_DENIED");
        jan.execute(DRAW, Map.of("token", token)).withoutErrors();

        // A selector who withdraws picks no more, and nobody is the selector
        TestBrowser.Response withdrawn = jan.execute(WITHDRAW, Map.of("token", token, "signupId", janEntry))
                .withoutErrors();
        assertThat(withdrawn.<List<Boolean>>read("$.data.withdrawFromQuickList.match.signups[*].selector"))
                .containsOnly(false);
        assertThat(jan.execute(DRAW, Map.of("token", token)).errorCode()).isEqualTo("ACCESS_DENIED");
    }

    @Test
    void selectorLinkLetsAnotherBrowserPickTheTeamsUntilReplaced() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 10).token();
        String kubaEntry = signupId(organizer.execute(ADD, Map.of("token", token, "name", "Kuba")).withoutErrors(),
                "Kuba");
        organizer.execute(CLOSE, Map.of("token", token, "closed", true)).withoutErrors();

        assertThat(organizer.execute(SELECTOR_LINK, Map.of("token", token)).errorCode()).isEqualTo("NO_SELECTOR");
        organizer.execute(CHOOSE_SELECTOR, Map.of("token", token, "signupId", kubaEntry)).withoutErrors();
        String link = organizer.execute(SELECTOR_LINK, Map.of("token", token)).withoutErrors()
                .read("$.data.renewQuickListSelectorLink");
        assertThat(link).matches("[A-Za-z0-9_-]{43}");

        TestBrowser kuba = browser();
        TestBrowser.Response claimed = kuba.execute(CLAIM_SELECTOR, Map.of("selectorToken", link)).withoutErrors();
        assertThat(claimed.<Boolean>read("$.data.claimQuickListSelector.selector")).isTrue();
        assertThat(claimed.<String>read("$.data.claimQuickListSelector.token")).isEqualTo(token);
        assertThat(claimed.setCookie()).startsWith(TestBrowser.COOKIE + "=");
        kuba.execute(DRAW, Map.of("token", token)).withoutErrors();

        // A new link: the old one and the browser that opened it lose the rights
        String renewed = organizer.execute(SELECTOR_LINK, Map.of("token", token)).withoutErrors()
                .read("$.data.renewQuickListSelectorLink");
        assertThat(kuba.execute(DRAW, Map.of("token", token)).errorCode()).isEqualTo("ACCESS_DENIED");
        assertThat(browser().execute(CLAIM_SELECTOR, Map.of("selectorToken", link)).errorCode())
                .isEqualTo("SELECTOR_LINK_INVALID");
        kuba.execute(CLAIM_SELECTOR, Map.of("selectorToken", renewed)).withoutErrors();

        // Nobody chosen: the link stops working
        Map<String, Object> nobody = new HashMap<>(Map.of("token", token));
        nobody.put("signupId", null);
        organizer.execute(CHOOSE_SELECTOR, nobody).withoutErrors();
        assertThat(kuba.execute(DRAW, Map.of("token", token)).errorCode()).isEqualTo("ACCESS_DENIED");
        assertThat(kuba.execute(CLAIM_SELECTOR, Map.of("selectorToken", renewed)).errorCode())
                .isEqualTo("SELECTOR_LINK_INVALID");
    }

    @Test
    void eachDateOfAWeeklyListStartsWithoutASelector() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 10).token();
        TestBrowser anna = browser();
        String annaEntry = signupId(signUp(anna, token, "Anna"), "Anna");
        organizer.execute(CHOOSE_SELECTOR, Map.of("token", token, "signupId", annaEntry)).withoutErrors();
        String link = organizer.execute(SELECTOR_LINK, Map.of("token", token)).withoutErrors()
                .read("$.data.renewQuickListSelectorLink");
        String matchId = organizer.execute(QUICK_LIST, Map.of("token", token)).read("$.data.quickList.match.id");
        jdbc.sql("""
                update match set starts_at = starts_at - interval '8 days', match_date = match_date - 8
                where id = ?::uuid""").param(matchId).update();

        jobs.run();

        TestBrowser.Response next = anna.execute(QUICK_LIST, Map.of("token", token)).withoutErrors();
        assertThat(next.<String>read("$.data.quickList.match.id")).isNotEqualTo(matchId);
        assertThat(next.<Boolean>read("$.data.quickList.selector")).isFalse();
        assertThat(browser().execute(CLAIM_SELECTOR, Map.of("selectorToken", link)).errorCode())
                .as("the link of an earlier date").isEqualTo("SELECTOR_LINK_INVALID");
    }

    @Test
    void closedSignupsStopPlayersButNotWithdrawingNorTheOrganizer() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 10).token();
        TestBrowser anna = browser();
        String annaEntry = signupId(signUp(anna, token, "Anna"), "Anna");

        assertThat(organizer.execute(CLOSE, Map.of("token", token, "closed", true)).withoutErrors()
                .<Boolean>read("$.data.closeQuickListSignups.match.signupsClosed")).isTrue();

        assertThat(browser().execute(SIGN_UP, Map.of("input", signUpInput(token, "Jan"))).errorCode())
                .isEqualTo("SIGNUPS_CLOSED");
        organizer.execute(ADD, Map.of("token", token, "name", "Kuba")).withoutErrors();
        anna.execute(WITHDRAW, Map.of("token", token, "signupId", annaEntry)).withoutErrors();

        organizer.execute(CLOSE, Map.of("token", token, "closed", false)).withoutErrors();
        assertThat(signUp(browser(), token, "Jan")
                .<List<String>>read("$.data.signUpForQuickList.match.signups[*].name")).containsExactly("Kuba", "Jan");
    }

    @Test
    void newOrganizerLinkReplacesTheOldOneAndOtherOrganizers() {
        TestBrowser organizer = browser();
        Created list = createList(organizer, 10);
        TestBrowser coOrganizer = browser();
        coOrganizer.execute(CLAIM, Map.of("organizerToken", list.organizerToken())).withoutErrors();

        String renewed = organizer.execute(RENEW, Map.of("token", list.token())).withoutErrors()
                .read("$.data.renewQuickListOrganizerLink");

        assertThat(renewed).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(list.organizerToken());
        assertThat(organizer.execute(QUICK_LIST, Map.of("token", list.token()))
                .<Boolean>read("$.data.quickList.organizer")).isTrue();
        assertThat(coOrganizer.execute(QUICK_LIST, Map.of("token", list.token()))
                .<Boolean>read("$.data.quickList.organizer")).isFalse();
        assertThat(browser().execute(CLAIM, Map.of("organizerToken", list.organizerToken())).errorCode())
                .isEqualTo("ORGANIZER_LINK_INVALID");
        assertThat(coOrganizer.execute(CLAIM, Map.of("organizerToken", renewed)).withoutErrors()
                .<Boolean>read("$.data.claimQuickList.organizer")).isTrue();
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
        Map<String, Object> tooSmall = input(date, 7);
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
    void textWithCharactersOutsideTheAllowListIsRefused() {
        LocalDate date = LocalDate.now(PlatformTime.ZONE).plusDays(3);
        for (Map.Entry<String, String> field : Map.of("venue", "Orlik ⚽", "note", "Zbiórka\u200B 19:50",
                "organizerName", "Jan\u00A0Kowalski").entrySet()) {
            Map<String, Object> input = input(date, 10);
            input.put(field.getKey(), field.getValue());
            assertThat(browser().execute(CREATE, Map.of("input", input)).errorCode()).as(field.getKey())
                    .isEqualTo("INVALID_INPUT");
        }

        TestBrowser organizer = browser();
        String token = createList(organizer, 10).token();
        assertThat(browser().execute(SIGN_UP, Map.of("input", signUpInput(token, "Jan\u200B"))).errorCode())
                .isEqualTo("INVALID_INPUT");
        assertThat(organizer.execute(ADD, Map.of("token", token, "name", "<b>Jan</b>")).errorCode())
                .isEqualTo("INVALID_INPUT");
        Map<String, Object> update = updateInput(token, 10);
        update.put("note", "Zbiórka 19:50 😀");
        assertThat(organizer.execute(UPDATE, Map.of("input", update)).errorCode()).isEqualTo("INVALID_INPUT");
        organizer.execute(CLOSE, Map.of("token", token, "closed", true)).withoutErrors();
        assertThat(organizer.execute(RENAME, Map.of("token", token, "side", "HOME", "name", "Biali\u202E"))
                .errorCode()).isEqualTo("INVALID_INPUT");
    }

    @Test
    void textIsKeptWithSingleSpacesAndAccentsJoinedToTheirLetters() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 10).token();
        signUp(browser(), token, "  Rene\u0301   Kowalski ");

        assertThat(browser().execute(SIGN_UP, Map.of("input", signUpInput(token, "René Kowalski"))).errorCode())
                .isEqualTo("NAME_TAKEN");
        Map<String, Object> update = updateInput(token, 10);
        update.put("venue", " Orlik   Słoneczna ");
        update.put("note", "Zbiórka  19:50 \n  Płatne");
        TestBrowser.Response updated = organizer.execute(UPDATE, Map.of("input", update)).withoutErrors();

        assertThat(updated.<List<String>>read("$.data.updateQuickList.match.signups[*].name"))
                .containsExactly("René Kowalski");
        assertThat(updated.<String>read("$.data.updateQuickList.match.venue")).isEqualTo("Orlik Słoneczna");
        assertThat(updated.<String>read("$.data.updateQuickList.match.note")).isEqualTo("Zbiórka 19:50\nPłatne");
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

    @Test
    void coachPadNotebookGetsThePublishedTeamsByThePlayersLinkWithoutCookies() {
        TestBrowser organizer = browser();
        String token = createList(organizer, 2).token();
        String annaEntry = signupId(signUp(browser(), token, "Anna"), "Anna");
        signUp(browser(), token, "Jan");
        signUp(browser(), token, "Ola");
        organizer.execute(CLOSE, Map.of("token", token, "closed", true)).withoutErrors();
        organizer.execute(ASSIGN, Map.of("token", token, "signupId", annaEntry, "side", "HOME")).withoutErrors();
        organizer.execute(RENAME, Map.of("token", token, "side", "HOME", "name", "Biali")).withoutErrors();

        TestBrowser.Response unpublished = browser().execute(COACHPAD, Map.of("token", token)).withoutErrors();
        assertThat(unpublished.<Boolean>read("$.data.quickList.match.lineupsPublished")).isFalse();
        assertThat(unpublished.<List<Object>>read("$.data.quickList.match.teams")).isEmpty();
        assertThat(unpublished.<List<Object>>read("$.data.quickList.match.signups[*].team"))
                .containsExactly(null, null, null);

        organizer.execute(PUBLISH, Map.of("token", token, "published", true)).withoutErrors();
        TestBrowser.Response published = browser().execute(COACHPAD, Map.of("token", token)).withoutErrors();

        assertThat(published.<String>read("$.data.quickList.token")).isEqualTo(token);
        assertThat(published.<String>read("$.data.quickList.match.id")).isNotBlank();
        assertThat(published.<String>read("$.data.quickList.match.date"))
                .isEqualTo(LocalDate.now(PlatformTime.ZONE).plusDays(7).toString());
        assertThat(published.<String>read("$.data.quickList.match.time")).isEqualTo("20:00:00");
        assertThat(published.<String>read("$.data.quickList.match.venue")).isNotBlank();
        assertThat(published.<Boolean>read("$.data.quickList.match.lineupsPublished")).isTrue();
        assertThat(published.<List<String>>read("$.data.quickList.match.teams[*].side"))
                .containsExactly("HOME", "AWAY");
        assertThat(published.<List<String>>read("$.data.quickList.match.teams[*].name"))
                .containsExactly("Biali", null);
        assertThat(published.<List<String>>read("$.data.quickList.match.signups[*].id")).doesNotContainNull();
        assertThat(published.<List<String>>read("$.data.quickList.match.signups[*].name"))
                .containsExactly("Anna", "Jan", "Ola");
        assertThat(published.<List<String>>read("$.data.quickList.match.signups[*].status"))
                .containsExactly("CONFIRMED", "CONFIRMED", "WAITLIST");
        assertThat(published.<List<String>>read("$.data.quickList.match.signups[*].team"))
                .containsExactly("HOME", null, null);

        assertThat(browser().execute(COACHPAD, Map.of("token", "NoSuchList12")).errorCode()).isEqualTo("NOT_FOUND");
    }

    private record Created(String token, String organizerToken) {
    }

    private Created createList(int limit) {
        return createList(browser(), limit);
    }

    /**
     * A list for a week from now. A limit below the API's minimum of 8 is set in the database afterwards, like a
     * list created before that minimum: tests of places and the waiting list stay short.
     */
    private Created createList(TestBrowser organizer, int limit) {
        TestBrowser.Response created = organizer.execute(CREATE,
                Map.of("input", input(LocalDate.now(PlatformTime.ZONE).plusDays(7), Math.max(limit, 8))))
                .withoutErrors();
        if (limit < 8) {
            jdbc.sql("update match set signup_limit = ? where id = ?::uuid")
                    .params(limit, created.<String>read("$.data.createQuickList.list.match.id")).update();
        }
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

    private static Map<String, Object> updateInput(String token, int limit) {
        Map<String, Object> input = input(LocalDate.now(PlatformTime.ZONE).plusDays(7), limit);
        input.remove("humanCheck");
        input.put("token", token);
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
