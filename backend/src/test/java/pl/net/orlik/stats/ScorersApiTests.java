package pl.net.orlik.stats;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;
import pl.net.orlik.common.PlatformTime;

/** The table of scorers of a group: what counts, the order and who sees it. */
@IntegrationTest
class ScorersApiTests {

    private static final String SCORERS = """
            query($id: UUID!) { result: groupScorers(groupId: $id) {
                matches players { place playerId name me matches goals assists } } }""";
    private static final String NAMES = "result.players[*].name";

    @Autowired
    HttpGraphQlTester graphQl;

    @Autowired
    JdbcClient jdbc;

    @Test
    void countsGoalsAssistsAndMatchesOfThoseWhoPlayed() {
        HttpGraphQlTester owner = as("scorers-owner");
        UUID group = createGroup(owner);
        run(owner, SCORERS, group).path("result.matches").entity(Integer.class).isEqualTo(0)
                .path("result.players").entityList(Object.class).hasSize(0);
        UUID me = jdbc.sql("SELECT id FROM player WHERE group_id = :id").param("id", group).query(UUID.class).single();
        UUID ania = addPlayer(owner, group, "Ania");
        UUID bartek = addPlayer(owner, group, "Bartek");
        UUID celina = addPlayer(owner, group, "Celina");
        addPlayer(owner, group, "Never played");

        UUID first = match(owner, group, me, ania, bartek, celina);
        UUID second = match(owner, group, me, ania, bartek, celina);
        startedAgo(first, "30 days");
        startedAgo(second, "1 hour");
        goal(owner, first, ania, bartek, false);
        goal(owner, first, ania, null, false);
        goal(owner, second, bartek, ania, false);
        goal(owner, second, bartek, null, false);
        goal(owner, second, celina, null, false);
        // An own goal is nobody's credit
        goal(owner, second, me, null, true);
        // Neither ahead nor called off counts
        match(owner, group, me, celina);
        UUID calledOff = match(owner, group, me, celina);
        run(owner, "mutation($id: UUID!) { cancelGroupMatch(matchId: $id) { past { id } } }", calledOff)
                .path("cancelGroupMatch").hasValue();
        startedAgo(calledOff, "2 days");

        GraphQlTester.Response table = run(owner, SCORERS, group);
        table.path("result.matches").entity(Integer.class).isEqualTo(2);
        table.path(NAMES).entityList(String.class).isEqualTo(List.of("Ania", "Bartek", "Celina", "Owner"));
        table.path("result.players[*].place").entityList(Integer.class).isEqualTo(List.of(1, 1, 3, 4));
        table.path("result.players[*].goals").entityList(Integer.class).isEqualTo(List.of(2, 2, 1, 0));
        table.path("result.players[*].assists").entityList(Integer.class).isEqualTo(List.of(1, 1, 0, 0));
        table.path("result.players[*].matches").entityList(Integer.class).isEqualTo(List.of(2, 2, 2, 2));
        table.path("result.players[*].me").entityList(Boolean.class).isEqualTo(List.of(false, false, false, true));

        // Of two with the same goals and assists, the one who needed fewer matches goes first, on the same place
        run(owner, "mutation($id: UUID!, $player: UUID!) { addToGroupMatch(matchId: $id, playerId: $player) "
                + "{ past { id } } }", oneMoreMatch(owner, group), ania).path("addToGroupMatch").hasValue();
        table = run(owner, SCORERS, group);
        table.path(NAMES).entityList(String.class).isEqualTo(List.of("Bartek", "Ania", "Celina", "Owner"));
        table.path("result.players[*].place").entityList(Integer.class).isEqualTo(List.of(1, 1, 3, 4));

        // Whoever leaves stays in the table, and loses only the name when deleted for good
        run(owner, "mutation($id: UUID!) { removePlayer(playerId: $id) { id } }", bartek);
        run(owner, SCORERS, group).path("result.players[0].name").entity(String.class).isEqualTo("Bartek");
        run(owner, "mutation($id: UUID!) { deleteFormerPlayer(playerId: $id) { id } }", bartek);
        run(owner, SCORERS, group).path("result.players[0].name").valueIsNull()
                .path("result.players[0].goals").entity(Integer.class).isEqualTo(2);
    }

    @Test
    void whoWaitedOrWithdrewDidNotPlay() {
        HttpGraphQlTester owner = as("scorers-waiting-owner");
        UUID group = createGroup(owner);
        UUID match = match(owner, group);
        for (int number = 1; number <= 9; number++) {
            add(owner, match, addPlayer(owner, group, "P" + number));
        }
        UUID withdrawn = addPlayer(owner, group, "Withdrawn");
        add(owner, match, withdrawn);
        run(owner, "mutation($id: UUID!, $player: UUID!) { removeFromGroupMatch(matchId: $id, playerId: $player) "
                + "{ upcoming { id } } }", match, withdrawn).path("removeFromGroupMatch").hasValue();
        startedAgo(match, "1 hour");

        run(owner, SCORERS, group).path(NAMES).entityList(String.class)
                .isEqualTo(List.of("P1", "P2", "P3", "P4", "P5", "P6", "P7", "P8"))
                .path("result.players[*].place").entityList(Integer.class).satisfies(places -> assertThat(places)
                        .containsOnly(1));
    }

    @Test
    void membersSeeItAlsoInAClosedGroupButStrangersDoNot() {
        HttpGraphQlTester owner = as("scorers-access-owner");
        UUID group = createGroup(owner);
        HttpGraphQlTester member = member(group, "scorers-member");

        run(member, SCORERS, group).path("result.players").entityList(Object.class).hasSize(0);
        run(owner, "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }", group).path("closeGroup.id").hasValue();
        run(member, SCORERS, group).path("result.players").entityList(Object.class).hasSize(0);
        expectCode(run(as("scorers-stranger"), SCORERS, group), "NOT_FOUND");
        expectCode(run(graphQl, SCORERS, group), "UNAUTHENTICATED");
    }

    private UUID oneMoreMatch(HttpGraphQlTester owner, UUID group) {
        UUID match = match(owner, group);
        startedAgo(match, "3 days");
        return match;
    }

    /** Four a side, eight places, the given players on the list. */
    private UUID match(HttpGraphQlTester owner, UUID group, UUID... players) {
        List<UUID> before = matchesOf(group);
        owner.document("""
                        mutation($id: UUID!, $date: Date!) { createGroupMatch(groupId: $id, input: {
                            date: $date, time: "20:00", venue: "Orlik", playersPerTeam: 4, withGoalkeeper: true,
                            signupLimit: 8, signupsEndHoursBefore: 1}) { upcoming { id } } }""")
                .variable("id", group).variable("date", LocalDate.now(PlatformTime.ZONE).plusDays(3).toString())
                .execute().path("createGroupMatch.upcoming").hasValue();
        UUID match = matchesOf(group).stream().filter(id -> !before.contains(id)).findFirst().orElseThrow();
        for (UUID player : players) {
            add(owner, match, player);
        }
        return match;
    }

    private List<UUID> matchesOf(UUID group) {
        return jdbc.sql("SELECT id FROM match WHERE group_id = :id").param("id", group).query(UUID.class).list();
    }

    private static void add(HttpGraphQlTester owner, UUID match, UUID player) {
        run(owner, "mutation($id: UUID!, $player: UUID!) { addToGroupMatch(matchId: $id, playerId: $player) "
                + "{ upcoming { id } } }", match, player).path("addToGroupMatch").hasValue();
    }

    private static void goal(HttpGraphQlTester owner, UUID match, UUID scorer, UUID assist, boolean ownGoal) {
        owner.document("""
                        mutation($id: UUID!, $scorer: UUID!, $assist: UUID, $own: Boolean!) {
                            addGroupMatchGoal(matchId: $id, goal: {
                                side: HOME, scorerId: $scorer, assistId: $assist, ownGoal: $own}) { past { id } } }""")
                .variable("id", match).variable("scorer", scorer).variable("assist", assist).variable("own", ownGoal)
                .execute().path("addGroupMatchGoal").hasValue();
    }

    private void startedAgo(UUID match, String ago) {
        jdbc.sql("""
                UPDATE match SET starts_at = now() - CAST(:ago AS interval),
                                 signup_deadline = now() - CAST(:ago AS interval) WHERE id = :id""")
                .param("ago", ago).param("id", match).update();
    }

    private static UUID addPlayer(HttpGraphQlTester owner, UUID group, String name) {
        return owner.document("""
                        mutation($id: UUID!, $name: String!) {
                            addPlayer(groupId: $id, input: {displayName: $name}) { players { id } } }""")
                .variable("id", group).variable("name", name).execute()
                .path("addPlayer.players[*].id").entityList(UUID.class).get().getLast();
    }

    private static UUID createGroup(HttpGraphQlTester user) {
        return user.document("""
                        mutation { createGroup(input: {name: "Ze strzelcami", ownerName: "Owner"}) { id } }""")
                .execute().path("createGroup.id").entity(UUID.class).get();
    }

    /** Straight into the database, without an invitation. */
    private HttpGraphQlTester member(UUID group, String sub) {
        HttpGraphQlTester user = as(sub);
        UUID account = user.documentName("me").execute().path("me.id").entity(UUID.class).get();
        jdbc.sql("""
                INSERT INTO player (id, group_id, account_id, display_name, role, joined_at, status,
                                    created_at, created_by, updated_at, updated_by, version, details_shared)
                VALUES (gen_random_uuid(), :group, :account, :sub, 'PLAYER', now(), 'ACTIVE',
                        now(), :account, now(), :account, 0, FALSE)""")
                .param("group", group).param("account", account).param("sub", sub).update();
        return user;
    }

    private static GraphQlTester.Response run(HttpGraphQlTester user, String document, UUID id, UUID player) {
        return user.document(document).variable("id", id).variable("player", player).execute();
    }

    private static GraphQlTester.Response run(HttpGraphQlTester user, String document, UUID id) {
        return user.document(document).variable("id", id).execute();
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
