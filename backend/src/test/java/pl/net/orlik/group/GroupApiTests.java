package pl.net.orlik.group;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Year;
import java.util.HashMap;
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

    private static final String GROUP_FIELDS = "id name myRole players { id displayName shirtNumber role me hasAccount }";
    private static final String CREATE = """
            mutation($input: CreateGroupInput!) { createGroup(input: $input) { %s } }""".formatted(GROUP_FIELDS);
    private static final String GROUP = "query($id: UUID!) { group(id: $id) { %s } }".formatted(GROUP_FIELDS);
    private static final String ADD = """
            mutation($group: UUID!, $input: PlayerInput!) { addPlayer(groupId: $group, input: $input) { %s } }"""
            .formatted(GROUP_FIELDS);
    private static final String UPDATE = """
            mutation($player: UUID!, $input: PlayerInput!) { updatePlayer(playerId: $player, input: $input) { %s } }"""
            .formatted(GROUP_FIELDS);
    private static final String REMOVE = """
            mutation($player: UUID!) { removePlayer(playerId: $player) { %s } }""".formatted(GROUP_FIELDS);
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

    @ParameterizedTest
    @CsvSource({"OWNER", "ADMIN"})
    void whoeverRunsTheGroupAddsCorrectsAndRemovesAPlayerWithoutAnAccount(String role) {
        HttpGraphQlTester owner = as("group-managed-owner-" + role);
        UUID group = createdId(owner, "Z kolegami");
        HttpGraphQlTester manager = owner;
        if (role.equals("ADMIN")) {
            manager = as("group-managed-admin");
            addPlayer(group, accountId(manager), "Admin", "ADMIN");
        }

        UUID player = addManaged(manager, group, "  Wojtek  K. ", 7);
        manager.document(GROUP).variable("id", group).execute()
                .path("group.players[-1:].displayName").entityList(String.class).isEqualTo(List.of("Wojtek K."))
                .path("group.players[-1:].shirtNumber").entityList(Integer.class).isEqualTo(List.of(7))
                .path("group.players[-1:].role").entityList(String.class).isEqualTo(List.of("PLAYER"))
                .path("group.players[-1:].hasAccount").entityList(Boolean.class).isEqualTo(List.of(false))
                .path("group.players[0].hasAccount").entity(Boolean.class).isEqualTo(true);

        update(manager, player, "Wojtas", null)
                .path("updatePlayer.players[-1:].displayName").entityList(String.class).isEqualTo(List.of("Wojtas"))
                .path("updatePlayer.players[-1:].id").entityList(UUID.class).isEqualTo(List.of(player));
        assertThat(jdbc.sql("SELECT count(*) FROM player WHERE id = :id AND shirt_number IS NULL")
                .param("id", player).query(Integer.class).single()).isOne();

        remove(manager, player).path("removePlayer.players[*].id").entityList(UUID.class).doesNotContain(player);
        expectCode(remove(manager, player), "NOT_FOUND");
    }

    @Test
    void namesAndNumbersMayRepeat() {
        HttpGraphQlTester owner = as("group-repeated");
        UUID group = createdId(owner, "Dwóch Marcinów");

        addManaged(owner, group, "Marcin", 9);
        addManaged(owner, group, "Marcin", 9);
    }

    @Test
    void whoeverRunsTheGroupCorrectsAlsoAPlayerWithAnAccount() {
        HttpGraphQlTester owner = as("group-account-owner");
        UUID group = createdId(owner, "Z kontami");
        HttpGraphQlTester member = as("group-account-member");
        addPlayer(group, accountId(member), "Marek", "PLAYER");
        List<UUID> players = playerIds(owner, group);

        update(owner, players.get(1), "Mareczek", 10)
                .path("updatePlayer.players[1].displayName").entity(String.class).isEqualTo("Mareczek")
                .path("updatePlayer.players[1].shirtNumber").entity(Integer.class).isEqualTo(10);
    }

    @Test
    void aMemberCorrectsOnlyTheirOwnProfileAndOnlyInAnOpenGroup() {
        HttpGraphQlTester owner = as("group-own-owner");
        UUID group = createdId(owner, "Własne profile");
        HttpGraphQlTester member = as("group-own-member");
        addPlayer(group, accountId(member), "Marek", "PLAYER");
        List<UUID> players = playerIds(owner, group);

        update(member, players.get(1), " Mareczek ", 10)
                .path("updatePlayer.myRole").entity(String.class).isEqualTo("PLAYER")
                .path("updatePlayer.players[1].displayName").entity(String.class).isEqualTo("Mareczek")
                .path("updatePlayer.players[1].shirtNumber").entity(Integer.class).isEqualTo(10);
        expectCode(update(member, players.get(0), "Obcy", null), "ACCESS_DENIED");
        expectCode(update(member, players.get(1), " ", null), "INVALID_INPUT");
        // Still only the owner's and admins' to do, also to oneself
        expectCode(remove(member, players.get(1)), "ACCESS_DENIED");

        owner.document("mutation($id: UUID!) { closeGroup(groupId: $id) { id } }").variable("id", group)
                .execute().path("closeGroup.id").hasValue();
        expectCode(update(member, players.get(1), "Marek", null), "GROUP_CLOSED");
    }

    @Test
    void detailsAreSeenByThePersonAndThoseWhoRunTheGroupUntilThePersonSharesThem() {
        HttpGraphQlTester owner = as("group-details-owner");
        UUID group = createdId(owner, "Dane zawodników");
        HttpGraphQlTester member = as("group-details-member");
        addPlayer(group, accountId(member), "Marek", "PLAYER");
        HttpGraphQlTester other = as("group-details-other");
        addPlayer(group, accountId(other), "Jan", "PLAYER");
        HttpGraphQlTester admin = as("group-details-admin");
        addPlayer(group, accountId(admin), "Ela", "ADMIN");
        UUID player = playerIds(owner, group).get(1);

        updateDetails(member, player, details(1985, 180, 82), null).path("updatePlayer.id").hasValue();
        Map<String, Object> hidden = Map.of("birthYear", 1985, "heightCm", 180, "weightKg", 82, "shared", false);
        for (HttpGraphQlTester allowed : List.of(member, owner, admin)) {
            assertThat(detailsSeen(allowed, group, player)).isEqualTo(hidden);
        }
        assertThat(detailsSeen(other, group, player)).isNull();
        assertThat(detailsSeen(as("operator-sub"), group, player)).isNull();

        updateDetails(member, player, null, true).path("updatePlayer.id").hasValue();
        assertThat(detailsSeen(other, group, player))
                .isEqualTo(Map.of("birthYear", 1985, "heightCm", 180, "weightKg", 82, "shared", true));
        assertThat(detailsSeen(as("operator-sub"), group, player)).isNull();

        // An admin corrects the values, but who sees them is not theirs to decide
        updateDetails(admin, player, details(1986, 180, 82), null).path("updatePlayer.id").hasValue();
        expectCode(updateDetails(admin, player, null, false), "ACCESS_DENIED");
        assertThat(detailsSeen(other, group, player)).containsEntry("birthYear", 1986).containsEntry("shared", true);

        // The consent was the person's: without their account nobody else sees the details any more
        owner.document("mutation($id: UUID!) { detachPlayerAccount(playerId: $id) { id } }").variable("id", player)
                .execute().path("detachPlayerAccount.id").hasValue();
        assertThat(detailsSeen(other, group, player)).isNull();
        assertThat(detailsSeen(owner, group, player)).containsEntry("birthYear", 1986).containsEntry("shared", false);
    }

    @Test
    void detailsAreOptionalAndWithinReason() {
        HttpGraphQlTester owner = as("group-details-limits");
        UUID group = createdId(owner, "Granice danych");
        UUID player = addManaged(owner, group, "Wojtek", 9);
        // Two years ahead: on New Year's Eve the year in Poland is already the next one
        int future = Year.now(Clock.systemUTC()).getValue() + 2;

        for (Map<String, Object> wrong : List.of(details(1899, null, null), details(future, null, null),
                details(null, 99, null), details(null, 251, null), details(null, null, 19), details(null, null, 251))) {
            expectCode(updateDetails(owner, player, wrong, null), "INVALID_INPUT");
        }
        updateDetails(owner, player, details(null, 175, null), null).path("updatePlayer.id").hasValue();
        // A correction of the name alone keeps them
        update(owner, player, "Wojtas", 9).path("updatePlayer.id").hasValue();
        assertThat(detailsSeen(owner, group, player)).containsEntry("heightCm", 175).containsEntry("weightKg", null);
        updateDetails(owner, player, details(null, null, null), null).path("updatePlayer.id").hasValue();
        assertThat(detailsSeen(owner, group, player)).containsEntry("heightCm", null);
        expectCode(updateDetails(owner, player, null, true), "ACCESS_DENIED");
    }

    @Test
    void aDetachedMemberNoLongerCorrectsTheProfile() {
        HttpGraphQlTester owner = as("group-lost-owner");
        UUID group = createdId(owner, "Odłączone profile");
        HttpGraphQlTester member = as("group-lost-member");
        addPlayer(group, accountId(member), "Marek", "PLAYER");
        UUID player = playerIds(owner, group).get(1);

        owner.document("mutation($id: UUID!) { detachPlayerAccount(playerId: $id) { id } }").variable("id", player)
                .execute().path("detachPlayerAccount.id").hasValue();
        expectCode(update(member, player, "Obcy", null), "NOT_FOUND");
    }

    @Test
    void nobodyElseManagesPlayers() {
        HttpGraphQlTester owner = as("group-guarded-owner");
        UUID group = createdId(owner, "Pilnowana");
        UUID player = addManaged(owner, group, "Wojtek", null);
        HttpGraphQlTester member = as("group-guarded-member");
        addPlayer(group, accountId(member), "Marek", "PLAYER");

        expectNoManaging(member, group, player, "ACCESS_DENIED");
        expectNoManaging(as("operator-sub"), group, player, "ACCESS_DENIED");
        HttpGraphQlTester stranger = as("group-guarded-stranger");
        createdId(stranger, "Własna");
        expectNoManaging(stranger, group, player, "NOT_FOUND");
        expectNoManaging(graphQl, group, player, "UNAUTHENTICATED");
        owner.document(GROUP).variable("id", group).execute()
                .path("group.players[*].displayName").entityList(String.class)
                .isEqualTo(List.of("Owner", "Wojtek", "Marek"));
    }

    @Test
    void refusesAPlayerWithoutAProperNameOrNumber() {
        HttpGraphQlTester owner = as("group-invalid-player");
        UUID group = createdId(owner, "Poprawna");

        expectCode(add(owner, group, " ", null), "INVALID_INPUT");
        expectCode(add(owner, group, "a".repeat(41), null), "INVALID_INPUT");
        expectCode(add(owner, group, "wojtek@example.com", null), "INVALID_INPUT");
        expectCode(add(owner, group, "Wojtek", 0), "INVALID_INPUT");
        expectCode(add(owner, group, "Wojtek", 100), "INVALID_INPUT");
        assertThat(playerIds(owner, group)).hasSize(1);
    }

    @Test
    void aGroupHasALimitOfPlayers() {
        HttpGraphQlTester owner = as("group-full");
        UUID group = createdId(owner, "Pełna");
        jdbc.sql("""
                INSERT INTO player (id, group_id, display_name, role, joined_at,
                                    status, created_at, created_by, updated_at, updated_by, version,
                                    details_shared)
                SELECT gen_random_uuid(), :group, 'Gracz', 'PLAYER', now(), 'ACTIVE', now(), :account, now(), :account, 0, FALSE
                FROM generate_series(1, 98)""")
                .param("group", group).param("account", accountId(owner)).update();

        addManaged(owner, group, "Ostatni", null);
        add(owner, group, "Za dużo", null).errors().satisfy(errors -> assertThat(errors).singleElement()
                .satisfies(error -> assertThat(error.getExtensions()).containsEntry("code", "GROUP_FULL")
                        .containsEntry("parameters", Map.of("max", 100))));
    }

    @Test
    void theOwnerMakesAMemberAnAdminAndBack() {
        HttpGraphQlTester owner = as("role-owner");
        UUID group = createdId(owner, "Z adminem");
        HttpGraphQlTester member = as("role-member");
        addPlayer(group, accountId(member), "Marek", "PLAYER");
        UUID player = playerIds(owner, group).get(1);

        setAdmin(owner, player, true).path("setAdmin.players[1].role").entity(String.class).isEqualTo("ADMIN");
        addManaged(member, group, "Wojtek", null);
        setAdmin(owner, player, false).path("setAdmin.players[1].role").entity(String.class).isEqualTo("PLAYER");
        expectCode(add(member, group, "Adam", null), "ACCESS_DENIED");
    }

    @Test
    void theOwnerHandsTheGroupOverToAnAdminAndMayThenLeave() {
        HttpGraphQlTester owner = as("handover-owner");
        UUID group = createdId(owner, "Przekazywana");
        HttpGraphQlTester admin = as("handover-admin");
        addPlayer(group, accountId(admin), "Marek", "PLAYER");
        UUID player = playerIds(owner, group).get(1);

        expectCode(handOver(owner, player), "NOT_AN_ADMIN");
        setAdmin(owner, player, true).path("setAdmin.id").hasValue();
        handOver(owner, player)
                .path("handOverGroup.myRole").entity(String.class).isEqualTo("ADMIN")
                .path("handOverGroup.players[*].role").entityList(String.class).isEqualTo(List.of("ADMIN", "OWNER"));
        expectCode(handOver(owner, player), "ACCESS_DENIED");
        owner.document("mutation($id: UUID!) { leaveGroup(groupId: $id) }").variable("id", group).execute()
                .path("leaveGroup").entity(Boolean.class).isEqualTo(true);
        admin.document(GROUP).variable("id", group).execute()
                .path("group.myRole").entity(String.class).isEqualTo("OWNER");
    }

    @Test
    void onlyTheOwnerDecidesAboutRolesAndOnlyOfOthersWithAccounts() {
        HttpGraphQlTester owner = as("role-guarded-owner");
        UUID group = createdId(owner, "Role pilnowane");
        HttpGraphQlTester admin = as("role-guarded-admin");
        addPlayer(group, accountId(admin), "Admin", "ADMIN");
        HttpGraphQlTester member = as("role-guarded-member");
        addPlayer(group, accountId(member), "Marek", "PLAYER");
        UUID managed = addManaged(owner, group, "Wojtek", null);
        List<UUID> players = playerIds(owner, group);

        for (HttpGraphQlTester user : List.of(admin, member, as("operator-sub"))) {
            expectCode(setAdmin(user, players.get(2), true), "ACCESS_DENIED");
            expectCode(handOver(user, players.get(1)), "ACCESS_DENIED");
        }
        expectCode(setAdmin(as("role-stranger"), players.get(2), true), "NOT_FOUND");
        expectCode(handOver(as("role-stranger"), players.get(1)), "NOT_FOUND");
        expectCode(setAdmin(graphQl, players.get(2), true), "UNAUTHENTICATED");
        expectCode(handOver(graphQl, players.get(1)), "UNAUTHENTICATED");
        expectCode(setAdmin(owner, players.get(0), false), "ACCESS_DENIED");
        expectCode(handOver(owner, players.get(0)), "NOT_AN_ADMIN");
        expectCode(setAdmin(owner, managed, true), "PLAYER_WITHOUT_ACCOUNT");
        expectCode(handOver(owner, managed), "NOT_AN_ADMIN");
        owner.document(GROUP).variable("id", group).execute().path("group.players[*].role")
                .entityList(String.class).isEqualTo(List.of("OWNER", "ADMIN", "PLAYER", "PLAYER"));
    }

    private static GraphQlTester.Response setAdmin(HttpGraphQlTester user, UUID player, boolean admin) {
        return user.document("""
                        mutation($player: UUID!, $admin: Boolean!) {
                            setAdmin(playerId: $player, admin: $admin) { %s } }""".formatted(GROUP_FIELDS))
                .variable("player", player).variable("admin", admin).execute();
    }

    private static GraphQlTester.Response handOver(HttpGraphQlTester user, UUID player) {
        return user.document("mutation($player: UUID!) { handOverGroup(playerId: $player) { %s } }"
                .formatted(GROUP_FIELDS)).variable("player", player).execute();
    }

    private static void expectNoManaging(HttpGraphQlTester user, UUID group, UUID player, String code) {
        expectCode(add(user, group, "Obcy", null), code);
        expectCode(update(user, player, "Obcy", null), code);
        expectCode(remove(user, player), code);
    }

    private static GraphQlTester.Response add(HttpGraphQlTester user, UUID group, String name, Integer number) {
        return user.document(ADD).variable("group", group).variable("input", player(name, number)).execute();
    }

    private static UUID addManaged(HttpGraphQlTester user, UUID group, String name, Integer number) {
        return add(user, group, name, number).path("addPlayer.players[*].id").entityList(UUID.class).get().getLast();
    }

    private static GraphQlTester.Response update(HttpGraphQlTester user, UUID player, String name, Integer number) {
        return user.document(UPDATE).variable("player", player).variable("input", player(name, number)).execute();
    }

    private static GraphQlTester.Response updateDetails(HttpGraphQlTester user, UUID player,
                                                        Map<String, Object> details, Boolean share) {
        Map<String, Object> input = new HashMap<>(player("Marek", null));
        input.put("details", details);
        return user.document("""
                        mutation($player: UUID!, $input: PlayerInput!, $share: Boolean) {
                            updatePlayer(playerId: $player, input: $input, shareDetails: $share) { id } }""")
                .variable("player", player).variable("input", input).variable("share", share).execute();
    }

    private static Map<String, Object> details(Integer birthYear, Integer heightCm, Integer weightKg) {
        Map<String, Object> details = new HashMap<>();
        details.put("birthYear", birthYear);
        details.put("heightCm", heightCm);
        details.put("weightKg", weightKg);
        return details;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> detailsSeen(HttpGraphQlTester user, UUID group, UUID player) {
        List<Map<String, Object>> players = (List<Map<String, Object>>) (List<?>) user.document("""
                        query($id: UUID!) {
                            group(id: $id) { players { id details { birthYear heightCm weightKg shared } } } }""")
                .variable("id", group).execute().path("group.players").entityList(Map.class).get();
        return (Map<String, Object>) players.stream().filter(seen -> seen.get("id").equals(player.toString()))
                .findFirst().orElseThrow().get("details");
    }

    private static GraphQlTester.Response remove(HttpGraphQlTester user, UUID player) {
        return user.document(REMOVE).variable("player", player).execute();
    }

    private static Map<String, Object> player(String name, Integer number) {
        return number == null ? Map.of("displayName", name) : Map.of("displayName", name, "shirtNumber", number);
    }

    private static List<UUID> playerIds(HttpGraphQlTester user, UUID group) {
        return user.document(GROUP).variable("id", group).execute()
                .path("group.players[*].id").entityList(UUID.class).get();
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
                                    status, created_at, created_by, updated_at, updated_by, version,
                                    details_shared)
                VALUES (:id, :group, :account, :name, :role, now(), 'ACTIVE', now(), :account, now(), :account, 0, FALSE)""")
                .param("id", UUID.randomUUID()).param("group", group).param("account", account)
                .param("name", name).param("role", role).update();
    }

    private static void expectCode(GraphQlTester.Response response, String code) {
        response.errors().satisfy(errors -> assertThat(errors).singleElement()
                .satisfies(error -> assertThat(error.getExtensions()).containsEntry("code", code)));
    }
}
