package pl.net.orlik.invitation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;

/** Removing people from a group, leaving it and coming back; here, as people join and return by invitations. */
@IntegrationTest
class LeavingGroupApiTests {

    private static final String FIELDS = """
            { myRole players { id role hasAccount } formerPlayers { id displayName shirtNumber leftAt } }""";
    private static final String GROUP = "query($id: UUID!) { group(id: $id) %s }".formatted(FIELDS);
    private static final String REMOVE = "mutation($id: UUID!) { removePlayer(playerId: $id) %s }".formatted(FIELDS);
    private static final String RESTORE = "mutation($id: UUID!) { restorePlayer(playerId: $id) %s }".formatted(FIELDS);
    private static final String DELETE = """
            mutation($id: UUID!) { deleteFormerPlayer(playerId: $id) %s }""".formatted(FIELDS);
    private static final String LEAVE = "mutation($id: UUID!) { leaveGroup(groupId: $id) }";
    private static final String INVITE = "mutation($id: UUID!) { invitePlayer(playerId: $id) { token } }";
    private static final String ACCEPT = """
            mutation($token: String!, $name: String!) { acceptInvitation(token: $token, displayName: $name) }""";
    private static final String UPDATE = """
            mutation($id: UUID!) { updatePlayer(playerId: $id, input: {displayName: "Inny"}) { id } }""";
    private static final String DETACH = "mutation($id: UUID!) { detachPlayerAccount(playerId: $id) { id } }";

    @Autowired
    HttpGraphQlTester graphQl;

    @Autowired
    JdbcClient jdbc;

    @Test
    void aRemovedPersonLosesAccessAndReturnsToTheirOldProfileOnlyWithANewInvitation() {
        HttpGraphQlTester owner = as("leave-owner");
        UUID group = createGroup(owner, "Z powrotami");
        UUID player = addPlayer(owner, group, "Wojtek", 7);
        String oldLink = invite(owner, player);
        HttpGraphQlTester wojtek = as("leave-wojtek");
        accept(wojtek, oldLink, "Wojtek").path("acceptInvitation").hasValue();

        GraphQlTester.Response removed = run(owner, REMOVE, player);
        removed.path("removePlayer.players").entityList(Object.class).hasSize(1)
                .path("removePlayer.formerPlayers[*].id").entityList(UUID.class).isEqualTo(List.of(player))
                .path("removePlayer.formerPlayers[0].displayName").entity(String.class).isEqualTo("Wojtek")
                .path("removePlayer.formerPlayers[0].shirtNumber").entity(Integer.class).isEqualTo(7);
        assertThat(removed.path("removePlayer.formerPlayers[0].leftAt").entity(OffsetDateTime.class).get())
                .isCloseTo(OffsetDateTime.now(), within(Duration.ofMinutes(1)));
        expectCode(run(wojtek, GROUP, group), "NOT_FOUND");
        wojtek.document("{ myGroups { id } }").execute().path("myGroups").entityList(Object.class).hasSize(0);
        expectCode(accept(wojtek, oldLink, "Wojtek"), "INVITATION_INVALID");

        run(owner, RESTORE, player)
                .path("restorePlayer.players[1].id").entity(UUID.class).isEqualTo(player)
                .path("restorePlayer.players[1].hasAccount").entity(Boolean.class).isEqualTo(false)
                .path("restorePlayer.formerPlayers").entityList(Object.class).hasSize(0);
        expectCode(run(wojtek, GROUP, group), "NOT_FOUND");
        expectCode(accept(wojtek, oldLink, "Wojtek"), "INVITATION_INVALID");
        accept(wojtek, invite(owner, player), "Wojtek").path("acceptInvitation").entity(UUID.class).isEqualTo(group);
        run(wojtek, GROUP, group).path("group.players[1].id").entity(UUID.class).isEqualTo(player);
    }

    @ParameterizedTest
    @CsvSource({"OWNER, ADMIN, true", "OWNER, PLAYER, true", "OWNER, OWNER, false", "ADMIN, PLAYER, true",
            "ADMIN, ADMIN, false", "ADMIN, OWNER, false"})
    void whoMayRemoveWhom(String role, String target, boolean allowed) {
        String test = "remove-" + role + "-" + target;
        HttpGraphQlTester owner = as(test + "-owner");
        UUID group = createGroup(owner, "Role");
        HttpGraphQlTester admin = join(owner, group, test + "-admin");
        join(owner, group, test + "-target");
        List<UUID> players = run(owner, GROUP, group).path("group.players[*].id").entityList(UUID.class).get();
        setRole(players.get(1), "ADMIN");
        UUID targetId = target.equals("OWNER") ? players.get(0) : players.get(2);
        if (target.equals("ADMIN")) {
            setRole(targetId, "ADMIN");
        }

        GraphQlTester.Response response = run(role.equals("OWNER") ? owner : admin, REMOVE, targetId);
        if (allowed) {
            response.path("removePlayer.formerPlayers[*].id").entityList(UUID.class).isEqualTo(List.of(targetId));
            run(owner, RESTORE, targetId)
                    .path("restorePlayer.players[2].role").entity(String.class).isEqualTo("PLAYER");
        } else {
            expectCode(response, "ACCESS_DENIED");
        }
    }

    @ParameterizedTest
    @CsvSource({"ADMIN", "PLAYER"})
    void aMemberLeavesOnTheirOwn(String role) {
        HttpGraphQlTester owner = as("leave-own-owner-" + role);
        UUID group = createGroup(owner, "Opuszczana");
        HttpGraphQlTester member = join(owner, group, "leave-own-" + role);
        UUID player = run(owner, GROUP, group).path("group.players[1].id").entity(UUID.class).get();
        setRole(player, role);

        run(member, LEAVE, group).path("leaveGroup").entity(Boolean.class).isEqualTo(true);
        expectCode(run(member, GROUP, group), "NOT_FOUND");
        expectCode(run(member, LEAVE, group), "NOT_FOUND");
        run(owner, GROUP, group).path("group.formerPlayers[*].id").entityList(UUID.class).isEqualTo(List.of(player));
    }

    @Test
    void theOwnerCannotLeaveAndOthersHaveNothingToLeave() {
        HttpGraphQlTester owner = as("leave-stuck-owner");
        UUID group = createGroup(owner, "Z ownerem");

        expectCode(run(owner, LEAVE, group), "OWNER_CANNOT_LEAVE");
        expectCode(run(as("leave-stranger"), LEAVE, group), "NOT_FOUND");
        expectCode(run(as("operator-sub"), LEAVE, group), "NOT_FOUND");
        expectCode(run(graphQl, LEAVE, group), "UNAUTHENTICATED");
        run(owner, GROUP, group).path("group.myRole").entity(String.class).isEqualTo("OWNER");
    }

    @Test
    void onlyThoseWhoRunTheGroupHandleFormerPlayers() {
        HttpGraphQlTester owner = as("former-owner");
        UUID group = createGroup(owner, "Z byłymi");
        UUID former = former(owner, group, "former-gone");
        HttpGraphQlTester member = join(owner, group, "former-member");

        run(member, GROUP, group).path("group.formerPlayers").valueIsNull();
        run(as("operator-sub"), GROUP, group).path("group.formerPlayers").valueIsNull();
        for (String mutation : List.of(RESTORE, DELETE)) {
            expectCode(run(member, mutation, former), "ACCESS_DENIED");
            expectCode(run(as("operator-sub"), mutation, former), "ACCESS_DENIED");
            expectCode(run(as("former-stranger"), mutation, former), "NOT_FOUND");
            expectCode(run(graphQl, mutation, former), "UNAUTHENTICATED");
        }
        run(owner, DELETE, former).path("deleteFormerPlayer.formerPlayers").entityList(Object.class).hasSize(0);
        expectCode(run(owner, RESTORE, former), "NOT_FOUND");
    }

    @Test
    void aFormerPlayerIsNotOnTheListForAnythingElseNorThoseOnTheListFormer() {
        HttpGraphQlTester owner = as("former-apart-owner");
        UUID group = createGroup(owner, "Osobno");
        UUID former = former(owner, group, "former-apart-gone");
        UUID active = addPlayer(owner, group, "Marek", null);

        for (String mutation : List.of(REMOVE, INVITE, UPDATE, DETACH)) {
            expectCode(run(owner, mutation, former), "NOT_FOUND");
        }
        for (String mutation : List.of(RESTORE, DELETE)) {
            expectCode(run(owner, mutation, active), "NOT_FOUND");
        }
        run(owner, GROUP, group).path("group.players").entityList(Object.class).hasSize(2);
    }

    @Test
    void formerPlayersDoNotCountToTheLimitButNeedAPlaceToReturn() {
        HttpGraphQlTester owner = as("former-full-owner");
        UUID group = createGroup(owner, "Pełna");
        UUID former = former(owner, group, "former-full-gone");
        jdbc.sql("""
                INSERT INTO player (id, group_id, display_name, role, joined_at, status,
                                    created_at, created_by, updated_at, updated_by, version,
                                    details_shared)
                SELECT gen_random_uuid(), id, 'Gracz', 'PLAYER', now(), 'ACTIVE',
                       now(), created_by, now(), created_by, 0, FALSE
                FROM player_group, generate_series(1, 98) WHERE id = :group""").param("group", group).update();

        UUID last = addPlayer(owner, group, "Setny", null);
        expectCode(run(owner, RESTORE, former), "GROUP_FULL");
        run(owner, REMOVE, last).path("removePlayer.formerPlayers").entityList(Object.class).hasSize(1);
        run(owner, RESTORE, former).path("restorePlayer.players").entityList(Object.class).hasSize(100);
    }

    /** Somebody who joined the group and was removed from it. */
    private UUID former(HttpGraphQlTester owner, UUID group, String sub) {
        join(owner, group, sub);
        UUID player = run(owner, GROUP, group).path("group.players[*].id").entityList(UUID.class).get().getLast();
        run(owner, REMOVE, player).path("removePlayer.players").hasValue();
        return player;
    }

    private HttpGraphQlTester as(String sub) {
        return graphQl.mutate()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.token(sub, sub + "@example.com")).build();
    }

    private static UUID createGroup(HttpGraphQlTester owner, String name) {
        return owner.document("mutation($input: CreateGroupInput!) { createGroup(input: $input) { id } }")
                .variable("input", Map.of("name", name, "ownerName", "Owner")).execute()
                .path("createGroup.id").entity(UUID.class).get();
    }

    private static UUID addPlayer(HttpGraphQlTester manager, UUID group, String name, Integer number) {
        Map<String, Object> input = number == null
                ? Map.of("displayName", name) : Map.of("displayName", name, "shirtNumber", number);
        return manager.document("""
                        mutation($group: UUID!, $input: PlayerInput!) {
                            addPlayer(groupId: $group, input: $input) { players { id } } }""")
                .variable("group", group).variable("input", input).execute()
                .path("addPlayer.players[*].id").entityList(UUID.class).get().getLast();
    }

    private static String invite(HttpGraphQlTester manager, UUID player) {
        return run(manager, INVITE, player).path("invitePlayer.token").entity(String.class).get();
    }

    private HttpGraphQlTester join(HttpGraphQlTester owner, UUID group, String sub) {
        HttpGraphQlTester guest = as(sub);
        accept(guest, invite(owner, addPlayer(owner, group, "Gracz", null)), "Gracz").path("acceptInvitation")
                .hasValue();
        return guest;
    }

    /** Straight into the database: granting roles does not exist yet. */
    private void setRole(UUID player, String role) {
        jdbc.sql("UPDATE player SET role = :role WHERE id = :id").param("role", role).param("id", player).update();
    }

    private static GraphQlTester.Response run(HttpGraphQlTester user, String document, UUID id) {
        return user.document(document).variable("id", id).execute();
    }

    private static GraphQlTester.Response accept(HttpGraphQlTester user, String token, String name) {
        return user.document(ACCEPT).variable("token", token).variable("name", name).execute();
    }

    private static List<String> codes(GraphQlTester.Response response) {
        List<String> codes = new java.util.ArrayList<>();
        response.errors().satisfy(errors -> errors.stream().map(ResponseError::getExtensions)
                .map(extensions -> String.valueOf(extensions.get("code"))).forEach(codes::add));
        return codes;
    }

    private static void expectCode(GraphQlTester.Response response, String code) {
        assertThat(codes(response)).containsExactly(code);
    }
}
