package pl.net.orlik.group;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;

/** Groups through the API: creating one, whose groups are listed and who may see a group. */
@IntegrationTest
class GroupApiTests {

    private static final String GROUP_FIELDS = "id name myRole players { id displayName role me }";
    private static final String CREATE = """
            mutation($input: CreateGroupInput!) { createGroup(input: $input) { %s } }""".formatted(GROUP_FIELDS);
    private static final String GROUP = "query($id: UUID!) { group(id: $id) { %s } }".formatted(GROUP_FIELDS);
    private static final String MY_GROUPS = "{ myGroups { id name myRole } }";

    @Autowired
    HttpGraphQlTester graphQl;

    @Autowired
    JdbcClient jdbc;

    @Test
    void whoeverCreatesAGroupBecomesItsOwnerAndFirstPlayer() {
        create(as("group-founder"), "  Czwartkowa  ekipa ", " Ania ")
                .path("createGroup.name").entity(String.class).isEqualTo("Czwartkowa ekipa")
                .path("createGroup.myRole").entity(String.class).isEqualTo("OWNER")
                .path("createGroup.players").entityList(Object.class).hasSize(1)
                .path("createGroup.players[0].displayName").entity(String.class).isEqualTo("Ania")
                .path("createGroup.players[0].role").entity(String.class).isEqualTo("OWNER")
                .path("createGroup.players[0].me").entity(Boolean.class).isEqualTo(true);
    }

    @Test
    void listsOnlyOnesOwnGroupsInTheOrderOfJoining() {
        HttpGraphQlTester anna = as("group-list-anna");
        createdId(anna, "Zielona");
        createdId(anna, "Biała");
        createdId(as("group-list-jan"), "Cudza");

        anna.document(MY_GROUPS).execute()
                .path("myGroups[*].name").entityList(String.class).isEqualTo(List.of("Zielona", "Biała"));
        as("group-list-nobody").document(MY_GROUPS).execute()
                .path("myGroups").entityList(Object.class).hasSize(0);
    }

    @ParameterizedTest
    @CsvSource({"ADMIN", "PLAYER"})
    void aMemberSeesTheGroupWithTheirOwnRole(String role) {
        UUID group = createdId(as("group-seen-owner-" + role), "Widoczna");
        HttpGraphQlTester member = as("group-seen-" + role);
        addPlayer(group, accountId(member), "Marek", role);

        member.document(GROUP).variable("id", group).execute()
                .path("group.myRole").entity(String.class).isEqualTo(role)
                .path("group.players[*].role").entityList(String.class).isEqualTo(List.of("OWNER", role))
                .path("group.players[*].me").entityList(Boolean.class).isEqualTo(List.of(false, true));
    }

    @Test
    void aStrangerCannotTellAGroupFromOneThatDoesNotExist() {
        UUID group = createdId(as("group-hidden-owner"), "Ukryta");
        HttpGraphQlTester stranger = as("group-stranger");

        expectCode(stranger.document(GROUP).variable("id", group).execute(), "NOT_FOUND");
        expectCode(stranger.document(GROUP).variable("id", UUID.randomUUID()).execute(), "NOT_FOUND");
    }

    @Test
    void anOperatorSeesAnyGroupWithoutARole() {
        UUID group = createdId(as("group-operated-owner"), "Serwisowana");
        HttpGraphQlTester operator = as("operator-sub");

        operator.document(GROUP).variable("id", group).execute()
                .path("group.name").entity(String.class).isEqualTo("Serwisowana")
                .path("group.myRole").valueIsNull()
                .path("group.players[0].me").entity(Boolean.class).isEqualTo(false);
        expectCode(operator.document(GROUP).variable("id", UUID.randomUUID()).execute(), "NOT_FOUND");
    }

    @Test
    void everythingNeedsSigningIn() {
        expectCode(create(graphQl, "Bez konta", "Nikt"), "UNAUTHENTICATED");
        expectCode(graphQl.document(MY_GROUPS).execute(), "UNAUTHENTICATED");
        expectCode(graphQl.document(GROUP).variable("id", UUID.randomUUID()).execute(), "UNAUTHENTICATED");
    }

    @Test
    void refusesEmptyTooLongAndForbiddenText() {
        HttpGraphQlTester anna = as("group-invalid");

        expectCode(create(anna, " ", "Ania"), "INVALID_INPUT");
        expectCode(create(anna, "a".repeat(61), "Ania"), "INVALID_INPUT");
        expectCode(create(anna, "Ekipa ⚽", "Ania"), "INVALID_INPUT");
        expectCode(create(anna, "Ekipa", " "), "INVALID_INPUT");
        expectCode(create(anna, "Ekipa", "a".repeat(41)), "INVALID_INPUT");
        expectCode(create(anna, "Ekipa", "ania@example.com"), "INVALID_INPUT");
        anna.document(MY_GROUPS).execute().path("myGroups").entityList(Object.class).hasSize(0);
    }

    @Test
    void theDatabaseKeepsOneOwnerAndOneProfilePerAccount() {
        HttpGraphQlTester owner = as("group-rules-owner");
        UUID group = createdId(owner, "Zasady");
        UUID other = accountId(as("group-rules-other"));

        assertThatThrownBy(() -> addPlayer(group, other, "Drugi owner", "OWNER"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> addPlayer(group, accountId(owner), "Drugi profil", "PLAYER"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private HttpGraphQlTester as(String sub) {
        return graphQl.mutate()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.token(sub, sub + "@example.com")).build();
    }

    private static GraphQlTester.Response create(HttpGraphQlTester user, String name, String ownerName) {
        return user.document(CREATE).variable("input", Map.of("name", name, "ownerName", ownerName)).execute();
    }

    private static UUID createdId(HttpGraphQlTester user, String name) {
        return create(user, name, "Owner").path("createGroup.id").entity(UUID.class).get();
    }

    private static UUID accountId(HttpGraphQlTester user) {
        return user.documentName("me").execute().path("me.id").entity(UUID.class).get();
    }

    /** Straight into the database: joining a group (invitations) and granting roles do not exist yet. */
    private void addPlayer(UUID group, UUID account, String name, String role) {
        jdbc.sql("""
                INSERT INTO player (id, group_id, account_id, display_name, role, joined_at,
                                    created_at, created_by, updated_at, updated_by, version)
                VALUES (:id, :group, :account, :name, :role, now(), now(), :account, now(), :account, 0)""")
                .param("id", UUID.randomUUID()).param("group", group).param("account", account)
                .param("name", name).param("role", role).update();
    }

    private static void expectCode(GraphQlTester.Response response, String code) {
        response.errors().satisfy(errors -> assertThat(errors).singleElement()
                .satisfies(error -> assertThat(error.getExtensions()).containsEntry("code", code)));
    }
}
