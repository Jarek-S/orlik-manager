package pl.net.orlik.invitation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

/** Invitations through the API: from adding a player without an account to that person seeing the group. */
@IntegrationTest
class InvitationApiTests {

    private static final String INVITE = """
            mutation($id: UUID!) { invitePlayer(playerId: $id) { token invitation { playerId expiresAt } } }""";
    private static final String REVOKE = "mutation($id: UUID!) { revokeInvitation(playerId: $id) }";
    private static final String ACCEPT = """
            mutation($token: String!, $name: String!) { acceptInvitation(token: $token, displayName: $name) }""";
    private static final String PREVIEW = """
            query($token: String!) { invitation(token: $token) { groupName playerName myGroupId } }""";
    private static final String PENDING = """
            query($id: UUID!) { groupInvitations(groupId: $id) { playerId expiresAt } }""";
    private static final String GROUP = """
            query($id: UUID!) { group(id: $id) { myRole players { id displayName shirtNumber role me hasAccount } } }""";
    private static final String DETACH = """
            mutation($id: UUID!) { detachPlayerAccount(playerId: $id) { players { id role hasAccount } } }""";

    @Autowired
    HttpGraphQlTester graphQl;

    @Autowired
    JdbcClient jdbc;

    @Test
    void theInvitedPersonTakesOverTheProfilePreparedForThem() {
        HttpGraphQlTester owner = as("invite-owner");
        UUID group = createGroup(owner, "Zapraszająca");
        UUID player = addPlayer(owner, group, "Wojtek", 7);
        GraphQlTester.Response invited = run(owner, INVITE, player);
        String token = invited.path("invitePlayer.token").entity(String.class).get();
        assertThat(invited.path("invitePlayer.invitation.expiresAt").entity(OffsetDateTime.class).get())
                .isBetween(OffsetDateTime.now().plus(Duration.ofDays(7)).minusMinutes(1),
                        OffsetDateTime.now().plus(Duration.ofDays(7)));
        run(owner, PENDING, group).path("groupInvitations[*].playerId").entityList(UUID.class)
                .isEqualTo(List.of(player));

        HttpGraphQlTester guest = as("invite-guest");
        preview(guest, token).path("invitation.playerName").entity(String.class).isEqualTo("Wojtek")
                .path("invitation.myGroupId").valueIsNull();
        accept(guest, token, " Wojtas ").path("acceptInvitation").entity(UUID.class).isEqualTo(group);

        run(guest, GROUP, group)
                .path("group.myRole").entity(String.class).isEqualTo("PLAYER")
                .path("group.players[1].id").entity(UUID.class).isEqualTo(player)
                .path("group.players[1].displayName").entity(String.class).isEqualTo("Wojtas")
                .path("group.players[1].shirtNumber").entity(Integer.class).isEqualTo(7)
                .path("group.players[1].me").entity(Boolean.class).isEqualTo(true)
                .path("group.players[1].hasAccount").entity(Boolean.class).isEqualTo(true);
        run(owner, PENDING, group).path("groupInvitations").entityList(Object.class).hasSize(0);
        // The link they used leads them to the group; nobody else gets anything out of it
        preview(guest, token).path("invitation.myGroupId").entity(UUID.class).isEqualTo(group);
        expectCode(preview(as("invite-late"), token), "INVITATION_INVALID");
        expectCode(accept(as("invite-late"), token, "Spóźniony"), "INVITATION_INVALID");
        expectCode(preview(graphQl, token), "INVITATION_INVALID");
        expectCode(run(owner, INVITE, player), "PLAYER_HAS_ACCOUNT");
    }

    @Test
    void withoutSigningInOnlyTheGroupsNameIsShown() {
        HttpGraphQlTester owner = as("invite-anonymous-owner");
        String token = invite(owner, addPlayer(owner, createGroup(owner, "Tylko nazwa"), "Wojtek", null));

        preview(graphQl, token)
                .path("invitation.groupName").entity(String.class).isEqualTo("Tylko nazwa")
                .path("invitation.playerName").valueIsNull()
                .path("invitation.myGroupId").valueIsNull();
        expectCode(accept(graphQl, token, "Wojtek"), "UNAUTHENTICATED");
        expectCode(preview(graphQl, "no-such-token"), "INVITATION_INVALID");
    }

    @Test
    void aNewLinkReplacesTheOldOneAndRevokingStopsIt() {
        HttpGraphQlTester owner = as("invite-replace-owner");
        UUID group = createGroup(owner, "Wymieniająca");
        UUID player = addPlayer(owner, group, "Wojtek", null);
        HttpGraphQlTester guest = as("invite-replace-guest");
        String first = invite(owner, player);
        String second = invite(owner, player);

        expectCode(accept(guest, first, "Wojtek"), "INVITATION_INVALID");
        preview(guest, second).path("invitation.groupName").hasValue();
        run(owner, REVOKE, player).path("revokeInvitation").entity(Boolean.class).isEqualTo(true);
        run(owner, REVOKE, player).path("revokeInvitation").entity(Boolean.class).isEqualTo(true);
        expectCode(accept(guest, second, "Wojtek"), "INVITATION_INVALID");
        run(owner, PENDING, group).path("groupInvitations").entityList(Object.class).hasSize(0);
    }

    @Test
    void anExpiredLinkStopsWorkingButStaysVisibleToTheAdmins() {
        HttpGraphQlTester owner = as("invite-expired-owner");
        UUID group = createGroup(owner, "Spóźniona");
        UUID player = addPlayer(owner, group, "Wojtek", null);
        String token = invite(owner, player);
        jdbc.sql("UPDATE invitation SET expires_at = now() WHERE player_id = :id").param("id", player).update();

        expectCode(preview(graphQl, token), "INVITATION_INVALID");
        expectCode(accept(as("invite-expired-guest"), token, "Wojtek"), "INVITATION_INVALID");
        run(owner, PENDING, group).path("groupInvitations").entityList(Object.class).hasSize(1);
    }

    @Test
    void aMemberCannotTakeASecondProfileAndTheLinkStaysForTheRightPerson() {
        HttpGraphQlTester owner = as("invite-member-owner");
        UUID group = createGroup(owner, "Bez duplikatów");
        String token = invite(owner, addPlayer(owner, group, "Wojtek", null));

        preview(owner, token).path("invitation.myGroupId").entity(UUID.class).isEqualTo(group);
        expectCode(accept(owner, token, "Ja"), "ALREADY_IN_GROUP");
        accept(as("invite-member-guest"), token, "Wojtek").path("acceptInvitation").entity(UUID.class)
                .isEqualTo(group);
    }

    @Test
    void removingThePlayerCancelsTheInvitation() {
        HttpGraphQlTester owner = as("invite-removed-owner");
        UUID player = addPlayer(owner, createGroup(owner, "Usuwająca"), "Wojtek", null);
        String token = invite(owner, player);

        run(owner, "mutation($id: UUID!) { removePlayer(playerId: $id) { id } }", player)
                .path("removePlayer.id").hasValue();
        expectCode(preview(graphQl, token), "INVITATION_INVALID");
    }

    @Test
    void refusesAnImproperName() {
        HttpGraphQlTester owner = as("invite-name-owner");
        String token = invite(owner, addPlayer(owner, createGroup(owner, "Imienna"), "Wojtek", null));
        HttpGraphQlTester guest = as("invite-name-guest");

        expectCode(accept(guest, token, " "), "INVALID_INPUT");
        expectCode(accept(guest, token, "a".repeat(41)), "INVALID_INPUT");
        expectCode(accept(guest, token, "w@example.com"), "INVALID_INPUT");
        accept(guest, token, "Wojtek").path("acceptInvitation").hasValue();
    }

    @Test
    void onlyThoseWhoRunTheGroupHandleInvitations() {
        HttpGraphQlTester owner = as("invite-guarded-owner");
        UUID group = createGroup(owner, "Strzeżona");
        HttpGraphQlTester member = join(owner, group, "invite-guarded-member");
        UUID player = addPlayer(owner, group, "Wojtek", null);

        for (String mutation : List.of(INVITE, REVOKE, DETACH)) {
            expectCode(run(member, mutation, player), "ACCESS_DENIED");
            expectCode(run(as("operator-sub"), mutation, player), "ACCESS_DENIED");
            expectCode(run(as("invite-guarded-stranger"), mutation, player), "NOT_FOUND");
            expectCode(run(graphQl, mutation, player), "UNAUTHENTICATED");
        }
        expectCode(run(member, PENDING, group), "ACCESS_DENIED");
        expectCode(run(as("invite-guarded-stranger"), PENDING, group), "NOT_FOUND");
    }

    @Test
    void detachingGivesTheProfileBackForAnotherInvitation() {
        HttpGraphQlTester owner = as("detach-owner");
        UUID group = createGroup(owner, "Odłączająca");
        UUID player = addPlayer(owner, group, "Wojtek", null);
        String token = invite(owner, player);
        HttpGraphQlTester wrong = as("detach-wrong");
        accept(wrong, token, "Nie ten").path("acceptInvitation").hasValue();

        run(owner, DETACH, player)
                .path("detachPlayerAccount.players[1].hasAccount").entity(Boolean.class).isEqualTo(false);
        expectCode(run(wrong, GROUP, group), "NOT_FOUND");
        expectCode(preview(wrong, token), "INVITATION_INVALID");
        expectCode(accept(wrong, token, "Nie ten"), "INVITATION_INVALID");
        accept(as("detach-right"), invite(owner, player), "Wojtek").path("acceptInvitation").entity(UUID.class)
                .isEqualTo(group);
    }

    @ParameterizedTest
    @CsvSource({"OWNER, ADMIN, true", "OWNER, OWNER, false", "ADMIN, PLAYER, true", "ADMIN, ADMIN, false",
            "ADMIN, OWNER, false"})
    void whoMayDetachWhom(String role, String target, boolean allowed) {
        String test = "detach-" + role + "-" + target;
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

        GraphQlTester.Response response = run(role.equals("OWNER") ? owner : admin, DETACH, targetId);
        if (allowed) {
            response.path("detachPlayerAccount.players[2].role").entity(String.class).isEqualTo("PLAYER")
                    .path("detachPlayerAccount.players[2].hasAccount").entity(Boolean.class).isEqualTo(false);
        } else {
            expectCode(response, "ACCESS_DENIED");
        }
    }

    @Test
    void ofTwoPeopleUsingTheLinkAtOnceOnlyOneJoins() throws Exception {
        HttpGraphQlTester owner = as("invite-race-owner");
        UUID group = createGroup(owner, "Wyścig");
        UUID player = addPlayer(owner, group, "Wojtek", null);
        HttpGraphQlTester[] guests = {as("invite-race-1"), as("invite-race-2")};
        for (HttpGraphQlTester guest : guests) {
            guest.document("{ me { id } }").execute().path("me.id").hasValue();
        }
        String token = invite(owner, player);
        CyclicBarrier start = new CyclicBarrier(guests.length);

        try (var threads = Executors.newFixedThreadPool(guests.length)) {
            List<Callable<List<String>>> tries = List.of(guests).stream()
                    .<Callable<List<String>>>map(guest -> () -> {
                        start.await();
                        return codes(accept(guest, token, "Wojtek"));
                    }).toList();
            List<String> codes = threads.invokeAll(tries).stream().map(Future::resultNow)
                    .flatMap(List::stream).toList();
            assertThat(codes).containsExactly("INVITATION_INVALID");
        }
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

    private static GraphQlTester.Response preview(HttpGraphQlTester user, String token) {
        return user.document(PREVIEW).variable("token", token).execute();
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
