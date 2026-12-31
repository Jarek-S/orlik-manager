package pl.net.orlik.invitation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.support.TransactionTemplate;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestIssuer;
import pl.net.orlik.TestTokens;
import pl.net.orlik.account.internal.AccountJobs;

/** Deleting one's account; here, as it reaches into groups, which people join by invitations. */
@IntegrationTest
class DeletingAccountApiTests {

    private static final String GROUP = """
            query($id: UUID!) { group(id: $id) { players { id hasAccount } formerPlayers { id displayName } } }""";

    @Autowired
    HttpGraphQlTester graphQl;

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    AccountJobs jobs;

    @Autowired
    TransactionTemplate transaction;

    @AfterEach
    void keycloakIsBack() {
        TestIssuer.setAdminApiAvailable(true);
    }

    @Test
    void profilesBecomeFormerPlayersAndTheAccountForgetsThePerson() {
        HttpGraphQlTester owner = as("del-owner");
        UUID group = createGroup(owner, "Zostaje");
        UUID closed = createGroup(owner, "Zamknięta");
        UUID player = join(owner, group, "del-member");
        UUID inClosed = join(owner, closed, "del-member");
        run(owner, "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }", closed)
                .path("closeGroup.id").hasValue();

        delete(as("del-member"), false).path("deleteAccount").entity(Boolean.class).isEqualTo(true);

        run(owner, GROUP, group).path("group.players").entityList(Object.class).hasSize(1)
                .path("group.formerPlayers[*].id").entityList(UUID.class).isEqualTo(List.of(player))
                .path("group.formerPlayers[0].displayName").entity(String.class).isEqualTo("Gracz");
        run(owner, GROUP, closed)
                .path("group.formerPlayers[*].id").entityList(UUID.class).isEqualTo(List.of(inClosed));
        assertThat(account("del-member")).containsEntry("email", null).containsEntry("email_verified", false)
                .containsEntry("platform_role", null)
                .hasEntrySatisfying("deleted_at", at -> assertThat(at).isNotNull())
                .hasEntrySatisfying("identity_removed_at", at -> assertThat(at).isNotNull());
        assertThat(TestIssuer.isUserDeleted("del-member")).isTrue();
    }

    @Test
    void withTheNamesRemovedNothingIsLeftInTheGroups() {
        HttpGraphQlTester owner = as("del-names-owner");
        UUID group = createGroup(owner, "Bez śladu");
        join(owner, group, "del-names-member");

        delete(as("del-names-member"), true).path("deleteAccount").entity(Boolean.class).isEqualTo(true);

        run(owner, GROUP, group).path("group.players").entityList(Object.class).hasSize(1)
                .path("group.formerPlayers").entityList(Object.class).hasSize(0);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void theOwnerOfAGroupAlsoAClosedOneCannotAndNothingChanges(boolean closed) {
        String sub = "del-refused-" + closed;
        HttpGraphQlTester owner = as(sub);
        HttpGraphQlTester other = as("del-refused-other-" + closed);
        UUID elsewhere = createGroup(other, "Cudza");
        join(other, elsewhere, sub);
        UUID own = createGroup(owner, "Własna");
        if (closed) {
            run(owner, "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }", own).path("closeGroup").hasValue();
        }

        expectCode(delete(owner, true), "OWNS_GROUP");

        run(owner, GROUP, elsewhere).path("group.players").entityList(Object.class).hasSize(2);
        assertThat(account(sub)).containsEntry("email", sub + "@example.com").containsEntry("deleted_at", null);
        assertThat(TestIssuer.isUserDeleted(sub)).isFalse();
    }

    @Test
    void aTokenIssuedEarlierNeitherWorksNorCreatesTheAccountAnew() {
        // An operator from the configuration: the role must not come back either
        String token = TestTokens.token("del-token", "boss@example.com");
        delete(withToken(token), false).path("deleteAccount").hasValue();

        assertThat(mvc.post().uri("/graphql").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"query":"{ me { id } }"}"""))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .containsHeader(HttpHeaders.WWW_AUTHENTICATE)
                .bodyJson().extractingPath("$.errors[0].extensions.code").isEqualTo("ACCOUNT_DELETED");
        assertThat(account("del-token")).containsEntry("email", null).containsEntry("platform_role", null);
    }

    @Test
    void theJobRepeatsRemovingTheUserUntilKeycloakAnswers() {
        TestIssuer.setAdminApiAvailable(false);
        delete(as("del-retry"), false).path("deleteAccount").entity(Boolean.class).isEqualTo(true);
        jobs.run();
        assertThat(account("del-retry")).containsEntry("identity_removed_at", null)
                .hasEntrySatisfying("deleted_at", at -> assertThat(at).isNotNull());

        TestIssuer.setAdminApiAvailable(true);
        jobs.run();
        assertThat(TestIssuer.isUserDeleted("del-retry")).isTrue();
        assertThat(account("del-retry").get("identity_removed_at")).isNotNull();
    }

    @Test
    void aUserAlreadyGoneFromKeycloakIsFine() {
        delete(as("del-gone"), false).path("deleteAccount").hasValue();
        jdbc.sql("UPDATE account SET identity_removed_at = NULL WHERE keycloak_sub = 'del-gone'").update();

        jobs.run();

        assertThat(account("del-gone").get("identity_removed_at")).isNotNull();
    }

    /** The request passes authentication, and only then the deletion, still uncommitted, is ahead of it. */
    @Test
    void aGroupCreatedAtTheMomentOfDeletingIsRefused() throws Exception {
        HttpGraphQlTester person = as("del-race");
        person.document("{ me { id } }").execute().path("me.id").hasValue();
        String token = token("del-race");
        CompletableFuture<GraphQlTester.Response> creating = new CompletableFuture<>();

        transaction.executeWithoutResult(status -> {
            jdbc.sql("""
                    UPDATE account SET deleted_at = now(), email = NULL, email_verified = FALSE
                    WHERE keycloak_sub = 'del-race'""").update();
            // The same token twice: nothing to refresh, so authentication does not wait for the lock
            Thread.startVirtualThread(() -> {
                try {
                    creating.complete(createGroupResponse(withToken(token), "Założona za późno"));
                } catch (Throwable e) {
                    creating.completeExceptionally(e);
                }
            });
            awaitBlockedQuery();
        });

        expectCode(creating.get(30, TimeUnit.SECONDS), "ACCOUNT_DELETED");
        assertThat(jdbc.sql("SELECT count(*) FROM player_group WHERE name = 'Założona za późno'")
                .query(Integer.class).single()).isZero();
    }

    @Test
    void onlyForSomebodySignedIn() {
        expectCode(delete(graphQl, false), "UNAUTHENTICATED");
    }

    private void awaitBlockedQuery() {
        for (int i = 0; i < 100; i++) {
            if (jdbc.sql("SELECT count(*) FROM pg_locks WHERE NOT granted").query(Integer.class).single() > 0) {
                return;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new AssertionError("The request did not wait for the deletion");
    }

    /** Signed in long ago, so that a request with it changes nothing in the account. */
    private static String token(String sub) {
        return TestTokens.token(sub, sub + "@example.com", claims -> claims.claim("auth_time", 1_700_000_000L));
    }

    private HttpGraphQlTester as(String sub) {
        return withToken(TestTokens.token(sub, sub + "@example.com"));
    }

    private HttpGraphQlTester withToken(String token) {
        return graphQl.mutate().header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build();
    }

    private static GraphQlTester.Response delete(HttpGraphQlTester user, boolean removeNames) {
        return user.document("mutation($names: Boolean!) { deleteAccount(removeNames: $names) }")
                .variable("names", removeNames).execute();
    }

    private static GraphQlTester.Response createGroupResponse(HttpGraphQlTester owner, String name) {
        return owner.document("mutation($input: CreateGroupInput!) { createGroup(input: $input) { id } }")
                .variable("input", Map.of("name", name, "ownerName", "Owner")).execute();
    }

    private static UUID createGroup(HttpGraphQlTester owner, String name) {
        return createGroupResponse(owner, name).path("createGroup.id").entity(UUID.class).get();
    }

    /** @return the player's id */
    private UUID join(HttpGraphQlTester owner, UUID group, String sub) {
        UUID player = owner.document("""
                        mutation($group: UUID!) {
                            addPlayer(groupId: $group, input: {displayName: "Gracz"}) { players { id } } }""")
                .variable("group", group).execute()
                .path("addPlayer.players[*].id").entityList(UUID.class).get().getLast();
        String token = run(owner, "mutation($id: UUID!) { invitePlayer(playerId: $id) { token } }", player)
                .path("invitePlayer.token").entity(String.class).get();
        as(sub).document("mutation($token: String!) { acceptInvitation(token: $token, displayName: \"Gracz\") }")
                .variable("token", token).execute().path("acceptInvitation").hasValue();
        return player;
    }

    private Map<String, Object> account(String sub) {
        return jdbc.sql("SELECT * FROM account WHERE keycloak_sub = ?").param(sub).query().singleRow();
    }

    private static GraphQlTester.Response run(HttpGraphQlTester user, String document, UUID id) {
        return user.document(document).variable("id", id).execute();
    }

    private static void expectCode(GraphQlTester.Response response, String code) {
        response.errors().satisfy(errors -> assertThat(errors).extracting(ResponseError::getExtensions)
                .extracting(extensions -> extensions.get("code")).containsExactly(code));
    }
}
