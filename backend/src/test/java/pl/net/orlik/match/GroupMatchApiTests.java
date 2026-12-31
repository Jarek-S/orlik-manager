package pl.net.orlik.match;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;
import pl.net.orlik.common.PlatformTime;

/** Matches of a group through the API: who sees and plans them, where, when and for how many. */
@IntegrationTest
class GroupMatchApiTests {

    private static final String FIELDS = """
            { id date time startsAt pitchId venue address playersPerTeam withGoalkeeper signupLimit signupDeadline
              signupsEndHoursBefore note }""";
    private static final String LISTS = "{ upcoming " + FIELDS + " past " + FIELDS + " }";
    private static final String LIST = "query($id: UUID!) { groupMatches(groupId: $id) " + LISTS + " }";
    private static final String CREATE = "mutation($id: UUID!, $input: GroupMatchInput!) "
            + "{ createGroupMatch(groupId: $id, input: $input) " + LISTS + " }";
    private static final String UPDATE = "mutation($id: UUID!, $input: GroupMatchInput!) "
            + "{ updateGroupMatch(matchId: $id, input: $input) " + LISTS + " }";
    private static final String DELETE = "mutation($id: UUID!) { deleteGroupMatch(matchId: $id) " + LISTS + " }";
    private static final String ADD_PITCH = """
            mutation($id: UUID!) { addPitch(groupId: $id,
                input: {name: "Orlik", address: "Sportowa 1", surface: GRASS}) { id } }""";
    private static final String DELETE_PITCH = "mutation($id: UUID!) { deletePitch(pitchId: $id) { id } }";

    @Autowired
    HttpGraphQlTester graphQl;

    @Autowired
    JdbcClient jdbc;

    @ParameterizedTest
    @ValueSource(strings = {"OWNER", "ADMIN"})
    void whoeverRunsTheGroupPlansChangesAndDeletesMatches(String role) {
        HttpGraphQlTester owner = as("match-owner-" + role);
        UUID group = createGroup(owner);
        HttpGraphQlTester manager = role.equals("OWNER") ? owner : member(group, "match-admin", role);
        UUID pitch = pitch(owner, group);

        Map<String, Object> later = input(10);
        later.put("signupsEndHoursBefore", 24);
        later.put("note", " Białe  koszulki ");
        UUID second = send(manager, CREATE, group, later)
                .path("createGroupMatch.upcoming[0].venue").entity(String.class).isEqualTo("Hala za miastem")
                .path("createGroupMatch.upcoming[0].note").entity(String.class).isEqualTo("Białe koszulki")
                .path("createGroupMatch.upcoming[0].signupsEndHoursBefore").entity(Integer.class).isEqualTo(24)
                .path("createGroupMatch.upcoming[0].id").entity(UUID.class).get();
        // The nearest first
        send(manager, CREATE, group, onPitch(input(3), pitch))
                .path("createGroupMatch.upcoming[*].venue").entityList(String.class)
                .isEqualTo(List.of("Orlik", "Hala za miastem"))
                .path("createGroupMatch.upcoming[0].address").entity(String.class).isEqualTo("Sportowa 1")
                .path("createGroupMatch.past").entityList(Object.class).hasSize(0);

        Map<String, Object> changed = onPitch(input(1), pitch);
        changed.put("playersPerTeam", 5);
        changed.put("withGoalkeeper", false);
        changed.put("signupLimit", 10);
        send(manager, UPDATE, second, changed)
                .path("updateGroupMatch.upcoming[0].id").entity(UUID.class).isEqualTo(second)
                .path("updateGroupMatch.upcoming[0].date").entity(String.class).isEqualTo(day(1))
                .path("updateGroupMatch.upcoming[0].playersPerTeam").entity(Integer.class).isEqualTo(5)
                .path("updateGroupMatch.upcoming[0].withGoalkeeper").entity(Boolean.class).isEqualTo(false)
                .path("updateGroupMatch.upcoming[0].note").valueIsNull();
        run(manager, DELETE, second).path("deleteGroupMatch.upcoming").entityList(Object.class).hasSize(1);
        expectCode(run(manager, DELETE, second), "NOT_FOUND");
    }

    @Test
    void membersAndOperatorsOnlySeeThemAndStrangersDoNot() {
        HttpGraphQlTester owner = as("match-guard-owner");
        UUID group = createGroup(owner);
        UUID match = create(owner, group);

        for (HttpGraphQlTester viewer : List.of(member(group, "match-guard-member", "PLAYER"), as("operator-sub"))) {
            run(viewer, LIST, group).path("groupMatches.upcoming").entityList(Object.class).hasSize(1);
            expectNoChanging(viewer, group, match, "ACCESS_DENIED");
        }
        HttpGraphQlTester stranger = as("match-guard-stranger");
        createGroup(stranger);
        expectCode(run(stranger, LIST, group), "NOT_FOUND");
        expectNoChanging(stranger, group, match, "NOT_FOUND");
        expectCode(run(graphQl, LIST, group), "UNAUTHENTICATED");
        expectNoChanging(graphQl, group, match, "UNAUTHENTICATED");
    }

    @Test
    void refusesWhatMakesNoSense() {
        HttpGraphQlTester owner = as("match-invalid");
        UUID group = createGroup(owner);
        UUID pitch = pitch(owner, group);

        expectRefused(owner, group, "MATCH_DATE_OUT_OF_RANGE", Map.of("date", day(-1)));
        expectRefused(owner, group, "MATCH_DATE_OUT_OF_RANGE", Map.of("date", day(400)));
        expectRefused(owner, group, "TOO_FEW_PLACES", Map.of("playersPerTeam", 8, "signupLimit", 15));
        expectRefused(owner, group, "INVALID_INPUT", Map.of("playersPerTeam", 3));
        expectRefused(owner, group, "INVALID_INPUT", Map.of("playersPerTeam", 12, "signupLimit", 24));
        expectRefused(owner, group, "INVALID_INPUT", Map.of("signupLimit", 51));
        expectRefused(owner, group, "INVALID_INPUT", Map.of("signupsEndHoursBefore", -1));
        // One place: not none, not two
        expectRefused(owner, group, "INVALID_INPUT", Map.of("venue", " "));
        expectRefused(owner, group, "INVALID_INPUT", Map.of("pitchId", pitch));
        run(owner, LIST, group).path("groupMatches.upcoming").entityList(Object.class).hasSize(0);
    }

    @Test
    void onlyTheGroupsOwnPitchesAndARemovedOneStaysInItsMatch() {
        HttpGraphQlTester owner = as("match-pitch");
        UUID group = createGroup(owner);
        UUID foreign = pitch(owner, createGroup(owner));
        expectCode(send(owner, CREATE, group, onPitch(input(3), foreign)), "NOT_FOUND");

        UUID pitch = pitch(owner, group);
        UUID match = send(owner, CREATE, group, onPitch(input(3), pitch))
                .path("createGroupMatch.upcoming[0].id").entity(UUID.class).get();
        run(owner, DELETE_PITCH, pitch).path("deletePitch").entityList(Object.class).hasSize(0);

        send(owner, UPDATE, match, onPitch(input(4), pitch))
                .path("updateGroupMatch.upcoming[0].venue").entity(String.class).isEqualTo("Orlik");
        expectCode(send(owner, CREATE, group, onPitch(input(5), pitch)), "NOT_FOUND");
        expectCode(send(owner, UPDATE, match, onPitch(input(4), foreign)), "NOT_FOUND");
    }

    @Test
    void aStartedMatchDoesNotChangeAndLaterIsAPastOne() {
        HttpGraphQlTester owner = as("match-started");
        UUID group = createGroup(owner);
        UUID match = create(owner, group);

        startedAgo(match, "1 hour");
        run(owner, LIST, group).path("groupMatches.upcoming").entityList(Object.class).hasSize(1);
        expectCode(send(owner, UPDATE, match, input(5)), "MATCH_STARTED");
        expectCode(run(owner, DELETE, match), "MATCH_STARTED");

        startedAgo(match, "4 hours");
        run(owner, LIST, group).path("groupMatches.upcoming").entityList(Object.class).hasSize(0)
                .path("groupMatches.past[*].id").entityList(UUID.class).isEqualTo(List.of(match));
    }

    @Test
    void aGroupHasALimitOfMatchesAhead() {
        HttpGraphQlTester owner = as("match-limit");
        UUID group = createGroup(owner);
        for (int number = 1; number <= 50; number++) {
            create(owner, group);
        }

        expectCode(send(owner, CREATE, group, input(3)), "MATCH_LIMIT");
    }

    @Test
    void nothingChangesInAClosedGroupAndADeletedOneTakesItsMatchesAlong() {
        HttpGraphQlTester owner = as("match-closed");
        UUID group = createGroup(owner);
        UUID match = send(owner, CREATE, group, onPitch(input(3), pitch(owner, group)))
                .path("createGroupMatch.upcoming[0].id").entity(UUID.class).get();
        run(owner, "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }", group).path("closeGroup.id").hasValue();

        expectNoChanging(owner, group, match, "GROUP_CLOSED");
        run(owner, LIST, group).path("groupMatches.upcoming").entityList(Object.class).hasSize(1);

        run(owner, "mutation($id: UUID!) { deleteGroup(groupId: $id) }", group)
                .path("deleteGroup").entity(Boolean.class).isEqualTo(true);
        assertThat(jdbc.sql("SELECT count(*) FROM match WHERE id = :id").param("id", match)
                .query(Integer.class).single()).isZero();
    }

    private static void expectNoChanging(HttpGraphQlTester user, UUID group, UUID match, String code) {
        expectCode(send(user, CREATE, group, input(3)), code);
        expectCode(send(user, UPDATE, match, input(3)), code);
        expectCode(run(user, DELETE, match), code);
    }

    private static void expectRefused(HttpGraphQlTester user, UUID group, String code, Map<String, Object> wrong) {
        Map<String, Object> input = input(3);
        input.putAll(wrong);
        expectCode(send(user, CREATE, group, input), code);
    }

    private void startedAgo(UUID match, String ago) {
        jdbc.sql("""
                UPDATE match SET starts_at = now() - CAST(:ago AS interval),
                                 signup_deadline = now() - CAST(:ago AS interval) WHERE id = :id""")
                .param("ago", ago).param("id", match).update();
    }

    /** @return the id of the nearest match */
    private static UUID create(HttpGraphQlTester user, UUID group) {
        return send(user, CREATE, group, input(3)).path("createGroupMatch.upcoming[0].id").entity(UUID.class).get();
    }

    private static UUID pitch(HttpGraphQlTester user, UUID group) {
        return run(user, ADD_PITCH, group).path("addPitch[0].id").entity(UUID.class).get();
    }

    private static Map<String, Object> input(int daysAhead) {
        Map<String, Object> input = new HashMap<>();
        input.put("date", day(daysAhead));
        input.put("time", "20:00");
        input.put("venue", "Hala za miastem");
        input.put("playersPerTeam", 7);
        input.put("withGoalkeeper", true);
        input.put("signupLimit", 14);
        input.put("signupsEndHoursBefore", 0);
        return input;
    }

    private static Map<String, Object> onPitch(Map<String, Object> input, UUID pitch) {
        input.remove("venue");
        input.put("pitchId", pitch);
        return input;
    }

    private static String day(int daysAhead) {
        return LocalDate.now(PlatformTime.ZONE).plusDays(daysAhead).toString();
    }

    private static GraphQlTester.Response send(HttpGraphQlTester user, String document, UUID id,
                                               Map<String, Object> input) {
        return user.document(document).variable("id", id).variable("input", input).execute();
    }

    private static GraphQlTester.Response run(HttpGraphQlTester user, String document, UUID id) {
        return user.document(document).variable("id", id).execute();
    }

    private static UUID createGroup(HttpGraphQlTester user) {
        return user.document("""
                        mutation { createGroup(input: {name: "Z meczami", ownerName: "Owner"}) { id } }""")
                .execute().path("createGroup.id").entity(UUID.class).get();
    }

    /** Straight into the database, without an invitation. */
    private HttpGraphQlTester member(UUID group, String sub, String role) {
        HttpGraphQlTester user = as(sub);
        UUID account = user.documentName("me").execute().path("me.id").entity(UUID.class).get();
        jdbc.sql("""
                INSERT INTO player (id, group_id, account_id, display_name, role, joined_at, status,
                                    created_at, created_by, updated_at, updated_by, version, details_shared)
                VALUES (gen_random_uuid(), :group, :account, 'Marek', :role, now(), 'ACTIVE',
                        now(), :account, now(), :account, 0, FALSE)""")
                .param("group", group).param("account", account).param("role", role).update();
        return user;
    }

    private HttpGraphQlTester as(String sub) {
        return graphQl.mutate()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.token(sub, sub + "@example.com")).build();
    }

    private static void expectCode(GraphQlTester.Response response, String code) {
        response.errors().satisfy(errors -> assertThat(errors).singleElement()
                .satisfies(error -> assertThat(error.getExtensions()).containsEntry("code", code)));
    }
}
