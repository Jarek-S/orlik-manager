package pl.net.orlik.invitation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;

/** Closing a group, opening it again and deleting it; here, as closing cancels invitations. */
@IntegrationTest
class ClosingGroupApiTests {

    private static final String GROUP = """
            query($id: UUID!) { group(id: $id) { closedAt players { id } formerPlayers { id } } }""";
    private static final String CLOSE = "mutation($id: UUID!) { closeGroup(groupId: $id) { closedAt myRole } }";
    private static final String REOPEN = "mutation($id: UUID!) { reopenGroup(groupId: $id) { closedAt } }";
    private static final String DELETE = "mutation($id: UUID!) { deleteGroup(groupId: $id) }";
    private static final String LEAVE = "mutation($id: UUID!) { leaveGroup(groupId: $id) }";
    private static final String ADD = """
            mutation($id: UUID!) { addPlayer(groupId: $id, input: {displayName: "Gracz"}) { players { id } } }""";
    private static final String INVITE = "mutation($id: UUID!) { invitePlayer(playerId: $id) { token } }";
    private static final String REMOVE = "mutation($id: UUID!) { removePlayer(playerId: $id) { id } }";
    private static final String ACCEPT = """
            mutation($token: String!) { acceptInvitation(token: $token, displayName: "Gracz") }""";

    @Autowired
    HttpGraphQlTester graphQl;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @Test
    void aClosedGroupIsStillSeenByItsMembersAfterTheOpenOnes() {
        HttpGraphQlTester owner = as("close-seen-owner");
        UUID group = createGroup(owner, "Zamykana");
        UUID open = createGroup(owner, "Otwarta");
        HttpGraphQlTester member = join(owner, group, "close-seen-member");

        GraphQlTester.Response closed = run(owner, CLOSE, group);
        closed.path("closeGroup.myRole").entity(String.class).isEqualTo("OWNER");
        OffsetDateTime closedAt = closed.path("closeGroup.closedAt").entity(OffsetDateTime.class).get();
        assertThat(closedAt).isCloseTo(OffsetDateTime.now(), within(Duration.ofMinutes(1)));

        run(member, GROUP, group).path("group.closedAt").hasValue()
                .path("group.players").entityList(Object.class).hasSize(2);
        owner.document("{ myGroups { id } }").execute()
                .path("myGroups[*].id").entityList(UUID.class).isEqualTo(List.of(open, group));
        // Closing again changes nothing
        assertThat(run(owner, CLOSE, group).path("closeGroup.closedAt").entity(OffsetDateTime.class).get())
                .isCloseTo(closedAt, within(Duration.ofMillis(1)));
    }

    @Test
    void nothingChangesInAClosedGroupUntilItIsOpenedAgain() {
        HttpGraphQlTester owner = as("close-frozen-owner");
        UUID group = createGroup(owner, "Zamrożona");
        join(owner, group, "close-frozen-former");
        join(owner, group, "close-frozen-member");
        List<UUID> players = players(owner, group);
        UUID former = players.get(1);
        UUID member = players.get(2);
        run(owner, REMOVE, former).path("removePlayer.id").hasValue();
        UUID managed = add(owner, group);
        run(owner, CLOSE, group).path("closeGroup.closedAt").hasValue();

        expectCode(run(owner, ADD, group), "GROUP_CLOSED");
        for (String change : List.of(INVITE, REMOVE,
                "mutation($id: UUID!) { revokeInvitation(playerId: $id) }",
                "mutation($id: UUID!) { updatePlayer(playerId: $id, input: {displayName: \"Inny\"}) { id } }")) {
            expectCode(run(owner, change, managed), "GROUP_CLOSED");
        }
        for (String change : List.of(REMOVE,
                "mutation($id: UUID!) { detachPlayerAccount(playerId: $id) { id } }",
                "mutation($id: UUID!) { setAdmin(playerId: $id, admin: true) { id } }",
                "mutation($id: UUID!) { handOverGroup(playerId: $id) { id } }")) {
            expectCode(run(owner, change, member), "GROUP_CLOSED");
        }
        for (String change : List.of("mutation($id: UUID!) { restorePlayer(playerId: $id) { id } }",
                "mutation($id: UUID!) { deleteFormerPlayer(playerId: $id) { id } }")) {
            expectCode(run(owner, change, former), "GROUP_CLOSED");
        }
        // A stranger still does not learn that the group exists
        expectCode(run(as("close-frozen-stranger"), ADD, group), "NOT_FOUND");

        run(owner, REOPEN, group).path("reopenGroup.closedAt").valueIsNull();
        run(owner, REOPEN, group).path("reopenGroup.closedAt").valueIsNull();
        run(owner, ADD, group).path("addPlayer.players").entityList(Object.class).hasSize(4);
    }

    @Test
    void closingCancelsInvitationsForGood() {
        HttpGraphQlTester owner = as("close-invite-owner");
        UUID group = createGroup(owner, "Z zaproszeniem");
        UUID other = createGroup(owner, "Inna");
        String token = invite(owner, add(owner, group));
        String otherToken = invite(owner, add(owner, other));
        HttpGraphQlTester guest = as("close-invite-guest");

        run(owner, CLOSE, group).path("closeGroup.closedAt").hasValue();
        expectCode(accept(guest, token), "INVITATION_INVALID");
        owner.document("query($id: UUID!) { groupInvitations(groupId: $id) { playerId } }").variable("id", group)
                .execute().path("groupInvitations").entityList(Object.class).hasSize(0);
        run(owner, REOPEN, group).path("reopenGroup.closedAt").valueIsNull();
        expectCode(accept(guest, token), "INVITATION_INVALID");
        accept(guest, otherToken).path("acceptInvitation").entity(UUID.class).isEqualTo(other);
    }

    @Test
    void aMemberMayLeaveAClosedGroup() {
        HttpGraphQlTester owner = as("close-leave-owner");
        UUID group = createGroup(owner, "Opuszczana");
        HttpGraphQlTester member = join(owner, group, "close-leave-member");
        run(owner, CLOSE, group).path("closeGroup.closedAt").hasValue();

        run(member, LEAVE, group).path("leaveGroup").entity(Boolean.class).isEqualTo(true);
        run(owner, GROUP, group).path("group.formerPlayers").entityList(Object.class).hasSize(1);
        expectCode(run(owner, LEAVE, group), "OWNER_CANNOT_LEAVE");
    }

    @Test
    void onlyTheOwnerClosesOpensAndDeletes() {
        HttpGraphQlTester owner = as("close-role-owner");
        UUID group = createGroup(owner, "Czyja");
        HttpGraphQlTester admin = join(owner, group, "close-role-admin");
        HttpGraphQlTester member = join(owner, group, "close-role-member");
        owner.document("mutation($id: UUID!) { setAdmin(playerId: $id, admin: true) { id } }")
                .variable("id", players(owner, group).get(1)).execute().path("setAdmin.id").hasValue();

        for (String mutation : List.of(CLOSE, REOPEN, DELETE)) {
            expectCode(run(admin, mutation, group), "ACCESS_DENIED");
            expectCode(run(member, mutation, group), "ACCESS_DENIED");
            expectCode(run(as("operator-sub"), mutation, group), "ACCESS_DENIED");
            expectCode(run(as("close-role-stranger"), mutation, group), "NOT_FOUND");
            expectCode(run(owner, mutation, UUID.randomUUID()), "NOT_FOUND");
            expectCode(run(graphQl, mutation, group), "UNAUTHENTICATED");
        }
        run(owner, GROUP, group).path("group.closedAt").valueIsNull();
    }

    @Test
    void deletingTakesAwayTheClosedGroupWithAllProfilesButNotTheAccounts() {
        HttpGraphQlTester owner = as("close-delete-owner");
        UUID group = createGroup(owner, "Usuwana");
        UUID kept = createGroup(owner, "Zostaje");
        join(owner, group, "close-delete-former");
        run(owner, REMOVE, players(owner, group).getLast()).path("removePlayer.id").hasValue();
        HttpGraphQlTester member = join(owner, group, "close-delete-member");
        invite(owner, add(owner, group));

        expectCode(run(owner, DELETE, group), "GROUP_NOT_CLOSED");
        run(owner, GROUP, group).path("group.players").entityList(Object.class).hasSize(3);
        run(owner, CLOSE, group).path("closeGroup.closedAt").hasValue();
        run(owner, DELETE, group).path("deleteGroup").entity(Boolean.class).isEqualTo(true);

        expectCode(run(owner, GROUP, group), "NOT_FOUND");
        expectCode(run(member, GROUP, group), "NOT_FOUND");
        assertThat(jdbc.sql("SELECT count(*) FROM player WHERE group_id = :id").param("id", group)
                .query(Long.class).single()).isZero();
        owner.document("{ myGroups { id } }").execute()
                .path("myGroups[*].id").entityList(UUID.class).isEqualTo(List.of(kept));
        member.document("{ me { id } }").execute().path("me.id").hasValue();
    }

    @Test
    void aChangeAtTheMomentOfClosingWaitsAndIsRefused() throws Exception {
        HttpGraphQlTester owner = as("close-race-owner");
        UUID group = createGroup(owner, "Wyścig");

        CompletableFuture<GraphQlTester.Response> adding = new TransactionTemplate(transactions).execute(closing -> {
            jdbc.sql("UPDATE player_group SET closed_at = now() WHERE id = :id").param("id", group).update();
            CompletableFuture<GraphQlTester.Response> waiting =
                    CompletableFuture.supplyAsync(() -> run(owner, ADD, group));
            assertThat(waiting.copy().completeOnTimeout(null, 500, TimeUnit.MILLISECONDS).join()).isNull();
            return waiting;
        });
        expectCode(adding.get(10, TimeUnit.SECONDS), "GROUP_CLOSED");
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

    private static UUID add(HttpGraphQlTester owner, UUID group) {
        return run(owner, ADD, group).path("addPlayer.players[*].id").entityList(UUID.class).get().getLast();
    }

    private static List<UUID> players(HttpGraphQlTester owner, UUID group) {
        return run(owner, GROUP, group).path("group.players[*].id").entityList(UUID.class).get();
    }

    private static String invite(HttpGraphQlTester owner, UUID player) {
        return run(owner, INVITE, player).path("invitePlayer.token").entity(String.class).get();
    }

    private HttpGraphQlTester join(HttpGraphQlTester owner, UUID group, String sub) {
        HttpGraphQlTester guest = as(sub);
        accept(guest, invite(owner, add(owner, group))).path("acceptInvitation").hasValue();
        return guest;
    }

    private static GraphQlTester.Response run(HttpGraphQlTester user, String document, UUID id) {
        return user.document(document).variable("id", id).execute();
    }

    private static GraphQlTester.Response accept(HttpGraphQlTester user, String token) {
        return user.document(ACCEPT).variable("token", token).execute();
    }

    private static void expectCode(GraphQlTester.Response response, String code) {
        response.errors().satisfy(errors -> assertThat(errors).map(ResponseError::getExtensions)
                .map(extensions -> String.valueOf(extensions.get("code"))).containsExactly(code));
    }
}
