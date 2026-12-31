package pl.net.orlik.pitch;

import static org.assertj.core.api.Assertions.assertThat;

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

/** A group's pitches through the API: who sees them, who changes them and what a pitch may be. */
@IntegrationTest
class PitchApiTests {

    private static final String LIST = """
            query($id: UUID!) { groupPitches(groupId: $id) { id name address surface } }""";
    private static final String ADD = """
            mutation($id: UUID!, $input: PitchInput!) {
                addPitch(groupId: $id, input: $input) { id name address surface } }""";
    private static final String UPDATE = """
            mutation($id: UUID!, $input: PitchInput!) {
                updatePitch(pitchId: $id, input: $input) { id name address surface } }""";
    private static final String DELETE = "mutation($id: UUID!) { deletePitch(pitchId: $id) { id name } }";
    private static final String CLOSE = "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }";

    @Autowired
    HttpGraphQlTester graphQl;

    @Autowired
    JdbcClient jdbc;

    @ParameterizedTest
    @ValueSource(strings = {"OWNER", "ADMIN"})
    void whoeverRunsTheGroupAddsCorrectsAndDeletesPitches(String role) {
        HttpGraphQlTester owner = as("pitch-owner-" + role);
        UUID group = createGroup(owner);
        HttpGraphQlTester manager = role.equals("OWNER") ? owner : member(group, "pitch-admin", role);

        UUID first = add(manager, group, " Orlik  Północ ", "ul. Sportowa 1, Kraków", "ARTIFICIAL_GRASS")
                .path("addPitch[0].name").entity(String.class).isEqualTo("Orlik Północ")
                .path("addPitch[0].address").entity(String.class).isEqualTo("ul. Sportowa 1, Kraków")
                .path("addPitch[0].surface").entity(String.class).isEqualTo("ARTIFICIAL_GRASS")
                .path("addPitch[0].id").entity(UUID.class).get();
        add(manager, group, "Hala", " ", "INDOOR")
                .path("addPitch[*].name").entityList(String.class).isEqualTo(List.of("Orlik Północ", "Hala"))
                .path("addPitch[1].address").valueIsNull();

        update(manager, first, "Plaża", null, "SAND")
                .path("updatePitch[*].name").entityList(String.class).isEqualTo(List.of("Plaża", "Hala"))
                .path("updatePitch[0].address").valueIsNull()
                .path("updatePitch[0].surface").entity(String.class).isEqualTo("SAND");
        run(manager, DELETE, first).path("deletePitch[*].name").entityList(String.class).isEqualTo(List.of("Hala"));
        expectCode(run(manager, DELETE, first), "NOT_FOUND");
    }

    @Test
    void membersAndOperatorsOnlySeeThemAndStrangersDoNot() {
        HttpGraphQlTester owner = as("pitch-guard-owner");
        UUID group = createGroup(owner);
        UUID pitch = add(owner, group, "Orlik", null, "GRASS").path("addPitch[0].id").entity(UUID.class).get();

        for (HttpGraphQlTester viewer : List.of(member(group, "pitch-guard-member", "PLAYER"), as("operator-sub"))) {
            run(viewer, LIST, group).path("groupPitches[*].name").entityList(String.class).isEqualTo(List.of("Orlik"));
            expectNoChanging(viewer, group, pitch, "ACCESS_DENIED");
        }
        HttpGraphQlTester stranger = as("pitch-guard-stranger");
        createGroup(stranger);
        expectCode(run(stranger, LIST, group), "NOT_FOUND");
        expectNoChanging(stranger, group, pitch, "NOT_FOUND");
        expectCode(run(graphQl, LIST, group), "UNAUTHENTICATED");
        expectNoChanging(graphQl, group, pitch, "UNAUTHENTICATED");
    }

    @Test
    void refusesAPitchWithoutAProperNameOrAddress() {
        HttpGraphQlTester owner = as("pitch-invalid");
        UUID group = createGroup(owner);

        expectCode(add(owner, group, " ", null, "GRASS"), "INVALID_INPUT");
        expectCode(add(owner, group, "a".repeat(61), null, "GRASS"), "INVALID_INPUT");
        expectCode(add(owner, group, "Orlik <b>", null, "GRASS"), "INVALID_INPUT");
        expectCode(add(owner, group, "Orlik", "a".repeat(121), "GRASS"), "INVALID_INPUT");
        run(owner, LIST, group).path("groupPitches").entityList(Object.class).hasSize(0);
    }

    @Test
    void aGroupHasALimitOfPitches() {
        HttpGraphQlTester owner = as("pitch-limit");
        UUID group = createGroup(owner);
        for (int number = 1; number <= 20; number++) {
            add(owner, group, "Boisko " + number, null, "OTHER").path("addPitch").entityList(Object.class)
                    .hasSize(number);
        }

        expectCode(add(owner, group, "Boisko 21", null, "OTHER"), "PITCH_LIMIT");
    }

    @Test
    void nothingChangesInAClosedGroupAndADeletedOneTakesItsPitchesAlong() {
        HttpGraphQlTester owner = as("pitch-closed");
        UUID group = createGroup(owner);
        UUID pitch = add(owner, group, "Orlik", null, "GRASS").path("addPitch[0].id").entity(UUID.class).get();
        run(owner, CLOSE, group).path("closeGroup.id").hasValue();

        expectNoChanging(owner, group, pitch, "GROUP_CLOSED");
        run(owner, LIST, group).path("groupPitches").entityList(Object.class).hasSize(1);

        run(owner, "mutation($id: UUID!) { deleteGroup(groupId: $id) }", group)
                .path("deleteGroup").entity(Boolean.class).isEqualTo(true);
        assertThat(jdbc.sql("SELECT count(*) FROM pitch WHERE id = :id").param("id", pitch)
                .query(Integer.class).single()).isZero();
    }

    private static void expectNoChanging(HttpGraphQlTester user, UUID group, UUID pitch, String code) {
        expectCode(add(user, group, "Obce", null, "GRASS"), code);
        expectCode(update(user, pitch, "Obce", null, "GRASS"), code);
        expectCode(run(user, DELETE, pitch), code);
    }

    private static GraphQlTester.Response add(HttpGraphQlTester user, UUID group, String name, String address,
                                              String surface) {
        return user.document(ADD).variable("id", group).variable("input", pitch(name, address, surface)).execute();
    }

    private static GraphQlTester.Response update(HttpGraphQlTester user, UUID pitch, String name, String address,
                                                 String surface) {
        return user.document(UPDATE).variable("id", pitch).variable("input", pitch(name, address, surface)).execute();
    }

    private static Map<String, Object> pitch(String name, String address, String surface) {
        Map<String, Object> input = new HashMap<>();
        input.put("name", name);
        input.put("address", address);
        input.put("surface", surface);
        return input;
    }

    private static GraphQlTester.Response run(HttpGraphQlTester user, String document, UUID id) {
        return user.document(document).variable("id", id).execute();
    }

    private static UUID createGroup(HttpGraphQlTester user) {
        return user.document("""
                        mutation { createGroup(input: {name: "Z boiskami", ownerName: "Owner"}) { id } }""")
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
