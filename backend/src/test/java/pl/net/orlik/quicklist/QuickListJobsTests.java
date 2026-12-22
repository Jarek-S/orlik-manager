package pl.net.orlik.quicklist;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestBrowser;
import pl.net.orlik.TestHumanCheck;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.quicklist.internal.QuickListJobs;

/**
 * The background job on real lists. Instead of moving the clock, a test moves a match back in time (in the database)
 * and runs the job as the scheduler would.
 */
@IntegrationTest
class QuickListJobsTests {

    private static final String FIELDS = "token repeatsWeekly match { id date time signupsClosed played signups { name } }";
    private static final String CREATE = """
            mutation($input: CreateQuickListInput!) { createQuickList(input: $input) { list { %s } } }"""
            .formatted(FIELDS);
    private static final String QUICK_LIST = """
            query($token: String!) { quickList(token: $token) { %s } }""".formatted(FIELDS);
    private static final String SIGN_UP = """
            mutation($input: SignUpForQuickListInput!) { signUpForQuickList(input: $input) { token } }""";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    QuickListJobs jobs;

    @Test
    void weeklyListMovesOnToTheSameHourAWeekLaterWithTheSameLinkAndNoEntries() {
        String token = createList(true);
        signUp(token, "Anna");
        String firstMatch = current(token).read("$.data.quickList.match.id");
        LocalDate playedOn = moveCurrentDateBack(token, 1);

        jobs.run();

        TestBrowser.Response next = current(token);
        assertThat(next.<String>read("$.data.quickList.match.id")).isNotEqualTo(firstMatch);
        assertThat(next.<String>read("$.data.quickList.match.date")).isEqualTo(playedOn.plusWeeks(1).toString());
        assertThat(next.<String>read("$.data.quickList.match.time")).isEqualTo("20:00:00");
        assertThat(next.<List<Object>>read("$.data.quickList.match.signups")).isEmpty();
        assertThat(next.<Boolean>read("$.data.quickList.match.played")).isFalse();
        assertThat(status(firstMatch)).isEqualTo("PLAYED");
    }

    @Test
    void matchJustStartedStaysTheCurrentDate() {
        String token = createList(true);
        String match = current(token).read("$.data.quickList.match.id");
        jdbc.sql("UPDATE match SET starts_at = now() - interval '30 minutes' WHERE id = ?")
                .param(UUID.fromString(match)).update();

        jobs.run();

        assertThat(current(token).<String>read("$.data.quickList.match.id")).isEqualTo(match);
        assertThat(status(match)).isEqualTo("SCHEDULED");
        assertThat(current(token).<Boolean>read("$.data.quickList.match.played")).isFalse();
    }

    @Test
    void weeklyListExpiresAfterFourDatesInARowWithoutSignUps() {
        String token = createList(true);
        String firstMatch = current(token).read("$.data.quickList.match.id");
        for (int date = 1; date <= 3; date++) {
            playCurrentDate(token);
        }
        signUp(token, "Anna");
        playCurrentDate(token);
        for (int date = 1; date <= 3; date++) {
            playCurrentDate(token);
        }
        current(token).withoutErrors();

        playCurrentDate(token);

        assertThat(current(token).errorCode()).isEqualTo("QUICK_LIST_EXPIRED");
        assertThat(jdbc.sql("SELECT count(*) FROM quick_list WHERE public_token = ?").param(token)
                .query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM match WHERE id = ?").param(UUID.fromString(firstMatch))
                .query(Long.class).single()).isZero();
    }

    @Test
    void listThatDoesNotRepeatExpiresThirtyDaysAfterItsMatch() {
        String recent = createList(false);
        String old = createList(false);
        signUp(old, "Anna");
        moveCurrentDateBack(recent, 1);
        moveCurrentDateBack(old, 31);

        jobs.run();

        assertThat(current(recent).withoutErrors().<Boolean>read("$.data.quickList.match.played")).isTrue();
        assertThat(current(old).errorCode()).isEqualTo("QUICK_LIST_EXPIRED");
        assertThat(jdbc.sql("SELECT count(*) FROM signup WHERE guest_name = 'Anna' AND match_id NOT IN "
                + "(SELECT match_id FROM quick_list_match)").query(Long.class).single()).isZero();
    }

    @Test
    void tracesOfExpiredListsAreForgottenAfterAYear() {
        jdbc.sql("INSERT INTO quick_list_expired VALUES ('OldTrace0001', now() - interval '400 days'), "
                + "('NewTrace0001', now() - interval '10 days')").update();

        jobs.run();

        assertThat(current("OldTrace0001").errorCode()).isEqualTo("NOT_FOUND");
        assertThat(current("NewTrace0001").errorCode()).isEqualTo("QUICK_LIST_EXPIRED");
    }

    /** Moves the current date back to yesterday and runs the job: the weekly list gets its next date. */
    private void playCurrentDate(String token) {
        moveCurrentDateBack(token, 1);
        jobs.run();
    }

    /**
     * Moves the current date (day and kick-off together) to {@code daysAgo} days before today.
     *
     * @return the day it is on now
     */
    private LocalDate moveCurrentDateBack(String token, int daysAgo) {
        TestBrowser.Response list = current(token);
        LocalDate date = LocalDate.parse(list.read("$.data.quickList.match.date"));
        LocalDate target = LocalDate.now(PlatformTime.ZONE).minusDays(daysAgo);
        int days = (int) ChronoUnit.DAYS.between(target, date);
        jdbc.sql("""
                UPDATE match SET match_date = match_date - :days, starts_at = starts_at - make_interval(days => :days)
                WHERE id = :id""")
                .param("days", days)
                .param("id", UUID.fromString(list.read("$.data.quickList.match.id")))
                .update();
        return target;
    }

    private String status(String matchId) {
        return jdbc.sql("SELECT status FROM match WHERE id = ?").param(UUID.fromString(matchId))
                .query(String.class).single();
    }

    private TestBrowser.Response current(String token) {
        return new TestBrowser(mvc).execute(QUICK_LIST, Map.of("token", token));
    }

    private String createList(boolean repeatsWeekly) {
        Map<String, Object> input = new HashMap<>();
        input.put("date", LocalDate.now(PlatformTime.ZONE).plusDays(7).toString());
        input.put("time", "20:00");
        input.put("venue", "Orlik Słoneczna");
        input.put("signupLimit", 10);
        input.put("repeatsWeekly", repeatsWeekly);
        input.put("humanCheck", TestHumanCheck.PASS);
        return new TestBrowser(mvc).execute(CREATE, Map.of("input", input)).withoutErrors()
                .read("$.data.createQuickList.list.token");
    }

    private void signUp(String token, String name) {
        new TestBrowser(mvc).execute(SIGN_UP, Map.of("input",
                Map.of("token", token, "name", name, "humanCheck", TestHumanCheck.PASS))).withoutErrors();
    }
}
