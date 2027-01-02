package pl.net.orlik.match;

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

/** Players of a group in its matches: signing up, the waiting list, what admins do and what happens when one leaves. */
@IntegrationTest
class GroupSignupApiTests {

    private static final String LISTS = """
            { upcoming { id signups { playerId name status waitlistPosition me } }
              past { id signups { name status } } }""";
    private static final String LIST = "query($id: UUID!) { result: groupMatches(groupId: $id) " + LISTS + " }";
    private static final String SIGN_UP = "mutation($id: UUID!) { result: signUpForGroupMatch(matchId: $id) "
            + LISTS + " }";
    private static final String WITHDRAW = "mutation($id: UUID!) { result: withdrawFromGroupMatch(matchId: $id) "
            + LISTS + " }";
    private static final String ADD = "mutation($id: UUID!, $player: UUID!) "
            + "{ result: addToGroupMatch(matchId: $id, playerId: $player) " + LISTS + " }";
    private static final String REMOVE = "mutation($id: UUID!, $player: UUID!) "
            + "{ result: removeFromGroupMatch(matchId: $id, playerId: $player) " + LISTS + " }";
    private static final String UP = "mutation($id: UUID!, $player: UUID!) "
            + "{ result: moveInGroupMatch(matchId: $id, playerId: $player, ontoList: true) " + LISTS + " }";
    private static final String DOWN = UP.replace("true", "false");
    private static final String SELECTORS = "{ upcoming { selector { playerId name me } signups { name } } }";
    private static final String LIST_SELECTOR = "query($id: UUID!) { result: groupMatches(groupId: $id) "
            + SELECTORS + " }";
    private static final String TEAMS = "{ upcoming { lineupsPublished teams { side name } signups { name team } } }";
    private static final String GOALS = "{ upcoming { score { home } goals { id side ownGoal scorer { name } "
            + "assist { name } } } past { goals { id side ownGoal scorer { name } assist { name } } } }";
    private static final String LIST_GOALS = "query($id: UUID!) { result: groupMatches(groupId: $id) " + GOALS + " }";
    private static final String LIST_TEAMS = "query($id: UUID!) { result: groupMatches(groupId: $id) " + TEAMS + " }";
    private static final String NAMES = "result.upcoming[0].signups[*].name";
    private static final String STATUSES = "result.upcoming[0].signups[*].status";

    @Autowired
    HttpGraphQlTester graphQl;

    @Autowired
    JdbcClient jdbc;

    @Test
    void membersSignUpWithdrawAndComeBackAtTheEnd() {
        HttpGraphQlTester owner = as("signup-owner");
        UUID group = createGroup(owner);
        HttpGraphQlTester member = member(group, "signup-member", "PLAYER");
        UUID match = createMatch(owner, group);

        run(member, SIGN_UP, match).path(NAMES).entityList(String.class).isEqualTo(List.of("signup-member"))
                .path("result.upcoming[0].signups[0].me").entity(Boolean.class).isEqualTo(true)
                .path("result.upcoming[0].signups[0].status").entity(String.class).isEqualTo("CONFIRMED");
        run(owner, SIGN_UP, match).path(NAMES).entityList(String.class).isEqualTo(List.of("signup-member", "Owner"))
                .path("result.upcoming[0].signups[*].me").entityList(Boolean.class).isEqualTo(List.of(false, true));
        // Twice changes nothing
        run(member, SIGN_UP, match).path(NAMES).entityList(String.class).hasSize(2);

        run(member, WITHDRAW, match).path(NAMES).entityList(String.class).isEqualTo(List.of("Owner"));
        run(member, WITHDRAW, match).path(NAMES).entityList(String.class).isEqualTo(List.of("Owner"));
        run(member, SIGN_UP, match).path(NAMES).entityList(String.class)
                .isEqualTo(List.of("Owner", "signup-member"));
    }

    @Test
    void whoeverComesWhenItIsFullWaitsAndTakesAFreedPlace() {
        HttpGraphQlTester owner = as("signup-full");
        UUID group = createGroup(owner);
        UUID match = createMatch(owner, group);
        List<UUID> players = fill(owner, group, match);
        HttpGraphQlTester member = member(group, "signup-waiting", "PLAYER");

        run(owner, SIGN_UP, match);
        run(member, SIGN_UP, match).path("result.upcoming[0].signups[8].status").entity(String.class)
                .isEqualTo("WAITLIST")
                .path("result.upcoming[0].signups[9].waitlistPosition").entity(Integer.class).isEqualTo(2);

        run(owner, REMOVE, match, players.get(3)).path(NAMES).entityList(String.class)
                .isEqualTo(List.of("P1", "P2", "P3", "P5", "P6", "P7", "P8", "Owner", "signup-waiting"))
                .path("result.upcoming[0].signups[7].status").entity(String.class).isEqualTo("CONFIRMED")
                .path("result.upcoming[0].signups[8].waitlistPosition").entity(Integer.class).isEqualTo(1);
    }

    @Test
    void anAdminMovesPeopleBetweenTheListAndTheWaitingList() {
        HttpGraphQlTester owner = as("signup-moving");
        UUID group = createGroup(owner);
        UUID match = createMatch(owner, group);
        List<UUID> players = fill(owner, group, match);
        UUID ninth = addPlayer(owner, group, "P9");
        UUID tenth = addPlayer(owner, group, "P10");
        run(owner, ADD, match, ninth);
        run(owner, ADD, match, tenth);

        // Past P9; the last on the list goes to the top of the waiting list
        run(owner, UP, match, tenth).path(NAMES).entityList(String.class)
                .isEqualTo(List.of("P1", "P2", "P3", "P4", "P5", "P6", "P7", "P10", "P8", "P9"))
                .path(STATUSES).entityList(String.class).satisfies(statuses -> assertThat(statuses)
                        .startsWith("CONFIRMED").endsWith("CONFIRMED", "WAITLIST", "WAITLIST"));
        run(owner, DOWN, match, players.getFirst()).path(NAMES).entityList(String.class)
                .isEqualTo(List.of("P2", "P3", "P4", "P5", "P6", "P7", "P10", "P8", "P1", "P9"));
        // Already there: nothing changes; not signed up: nobody to move
        run(owner, UP, match, tenth).path("result.upcoming[0].signups[6].name").entity(String.class).isEqualTo("P10");
        expectCode(run(owner, UP, match, addPlayer(owner, group, "P11")), "NOT_FOUND");
        // Whoever comes later is still last
        run(owner, SIGN_UP, match).path("result.upcoming[0].signups[10].name").entity(String.class)
                .isEqualTo("Owner");
    }

    @Test
    void afterTheDeadlineOnlyAdminsAddButAnybodyWithdrawsUntilTheKickOff() {
        HttpGraphQlTester owner = as("signup-deadline");
        UUID group = createGroup(owner);
        HttpGraphQlTester member = member(group, "signup-late", "PLAYER");
        UUID player = addPlayer(owner, group, "P1");
        UUID match = createMatch(owner, group);
        UUID memberId = run(member, SIGN_UP, match).path("result.upcoming[0].signups[0].playerId")
                .entity(UUID.class).get();
        jdbc.sql("UPDATE match SET signup_deadline = now() - interval '1 minute' WHERE id = :id").param("id", match)
                .update();

        expectCode(run(owner, SIGN_UP, match), "SIGNUPS_CLOSED");
        run(owner, ADD, match, player).path(NAMES).entityList(String.class).hasSize(2);
        run(member, WITHDRAW, match).path(NAMES).entityList(String.class).isEqualTo(List.of("P1"));
        // Somebody with an account can come back only through an admin, and still withdraws themselves
        expectCode(run(member, SIGN_UP, match), "SIGNUPS_CLOSED");
        run(owner, ADD, match, memberId).path(NAMES).entityList(String.class).isEqualTo(List.of("P1", "signup-late"));
        run(member, LIST, group).path("result.upcoming[0].signups[1].me").entity(Boolean.class).isEqualTo(true);
        run(member, WITHDRAW, match).path(NAMES).entityList(String.class).isEqualTo(List.of("P1"));

        startedAgo(match, "1 minute");
        expectCode(run(member, SIGN_UP, match), "MATCH_STARTED");
        expectCode(run(member, WITHDRAW, match), "MATCH_STARTED");
        expectCode(run(owner, DOWN, match, player), "MATCH_STARTED");
    }

    @Test
    void afterTheKickOffAdminsCorrectWhoPlayed() {
        HttpGraphQlTester owner = as("played-owner");
        UUID group = createGroup(owner);
        HttpGraphQlTester member = member(group, "played-member", "PLAYER");
        UUID match = createMatch(owner, group);
        List<UUID> players = fill(owner, group, match);
        run(member, SIGN_UP, match);
        UUID memberId = playerOf(group, "played-member");
        UUID tenth = addPlayer(owner, group, "P10");
        run(owner, ADD, match, tenth);
        UUID late = addPlayer(owner, group, "Late");
        UUID absent = players.getFirst();
        teams(owner, "drawGroupMatchTeams(matchId: $id)", match);
        startedAgo(match, "1 hour");

        // Did not come: out of the teams too, and nobody who waited takes the place
        run(owner, REMOVE, match, absent).path(NAMES).entityList(String.class)
                .isEqualTo(List.of("P2", "P3", "P4", "P5", "P6", "P7", "P8", "played-member", "P10"))
                .path(STATUSES).entityList(String.class).satisfies(statuses -> assertThat(statuses)
                        .endsWith("CONFIRMED", "WAITLIST", "WAITLIST"));
        assertThat(jdbc.sql("SELECT count(*) FROM lineup_entry WHERE match_id = :id").param("id", match)
                .query(Integer.class).single()).isEqualTo(7);
        // Came at the last moment, or waited and played: on the list, also above the eight places
        run(owner, ADD, match, late).path(NAMES).entityList(String.class)
                .isEqualTo(List.of("P2", "P3", "P4", "P5", "P6", "P7", "P8", "Late", "played-member", "P10"));
        run(owner, UP, match, tenth).path(NAMES).entityList(String.class)
                .isEqualTo(List.of("P2", "P3", "P4", "P5", "P6", "P7", "P8", "Late", "P10", "played-member"))
                .path(STATUSES).entityList(String.class).satisfies(statuses -> assertThat(statuses)
                        .endsWith("CONFIRMED", "WAITLIST"));
        run(owner, ADD, match, absent).path("result.upcoming[0].signups[9].name").entity(String.class).isEqualTo("P1")
                .path("result.upcoming[0].signups[9].status").entity(String.class).isEqualTo("CONFIRMED");
        // Adding somebody who waited is the same as moving them
        run(owner, ADD, match, memberId).path(STATUSES).entityList(String.class)
                .satisfies(statuses -> assertThat(statuses).hasSize(11).containsOnly("CONFIRMED"));

        goal(owner, match, "HOME", late, tenth, false).path("result.upcoming[0].goals").hasValue();
        startedAgo(match, "30 days");
        expectCode(run(owner, REMOVE, match, late), "PLAYER_HAS_GOALS");
        expectCode(run(owner, REMOVE, match, tenth), "PLAYER_HAS_GOALS");
        run(owner, REMOVE, match, absent).path("result.past[0].signups").entityList(Object.class).hasSize(10);
        expectCode(run(owner, DOWN, match, late), "MATCH_STARTED");
        expectCode(run(member, REMOVE, match, absent), "ACCESS_DENIED");
        expectCode(run(member, WITHDRAW, match), "MATCH_STARTED");

        // Without any match played the profile is deleted for good
        run(owner, "mutation($id: UUID!) { removePlayer(playerId: $id) { formerPlayers { id } } }", absent)
                .path("removePlayer.formerPlayers").entityList(Object.class).hasSize(0);
    }

    @Test
    void onlyMembersSignUpAndOnlyAdminsDecideAboutOthers() {
        HttpGraphQlTester owner = as("signup-guard");
        UUID group = createGroup(owner);
        UUID match = createMatch(owner, group);
        HttpGraphQlTester member = member(group, "signup-guard-member", "PLAYER");
        UUID player = addPlayer(owner, group, "P1");
        HttpGraphQlTester stranger = as("signup-guard-stranger");
        UUID foreign = addPlayer(stranger, createGroup(stranger), "Obcy");

        expectCode(run(stranger, SIGN_UP, match), "NOT_FOUND");
        expectCode(run(as("operator-sub"), SIGN_UP, match), "ACCESS_DENIED");
        expectCode(run(graphQl, SIGN_UP, match), "UNAUTHENTICATED");
        for (String change : List.of(ADD, REMOVE, UP)) {
            expectCode(run(member, change, match, player), "ACCESS_DENIED");
            expectCode(run(stranger, change, match, player), "NOT_FOUND");
        }
        expectCode(run(stranger, ADD, match, foreign), "NOT_FOUND");
        // Runs both groups, but the player is not in this one
        member(groupOf(foreign), "signup-guard", "ADMIN");
        expectCode(run(owner, ADD, match, foreign), "NOT_FOUND");
        UUID memberId = run(member, SIGN_UP, match).path("result.upcoming[0].signups[0].playerId")
                .entity(UUID.class).get();
        run(owner, REMOVE, match, memberId).path(NAMES).entityList(String.class).hasSize(0);

        run(owner, "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }", group).path("closeGroup.id").hasValue();
        expectCode(run(member, SIGN_UP, match), "GROUP_CLOSED");
        expectCode(run(member, WITHDRAW, match), "GROUP_CLOSED");
        expectCode(run(owner, ADD, match, player), "GROUP_CLOSED");
    }

    @Test
    void whoeverLeavesFreesPlacesAheadAndStaysInMatchesPlayed() {
        HttpGraphQlTester owner = as("signup-leaving");
        UUID group = createGroup(owner);
        HttpGraphQlTester member = member(group, "signup-leaver", "PLAYER");
        UUID played = createMatch(owner, group);
        run(member, SIGN_UP, played);
        startedAgo(played, "5 hours");
        UUID ahead = createMatch(owner, group);
        run(member, SIGN_UP, ahead);
        fill(owner, group, ahead);
        run(owner, LIST, group).path("result.upcoming[0].signups[8].status").entity(String.class)
                .isEqualTo("WAITLIST");

        run(member, "mutation($id: UUID!) { leaveGroup(groupId: $id) }", group).path("leaveGroup").hasValue();

        run(owner, LIST, group).path(NAMES).entityList(String.class)
                .isEqualTo(List.of("P1", "P2", "P3", "P4", "P5", "P6", "P7", "P8"))
                .path(STATUSES).entityList(String.class).satisfies(statuses -> assertThat(statuses)
                        .containsOnly("CONFIRMED"))
                .path("result.past[0].signups[0].name").entity(String.class).isEqualTo("signup-leaver");
    }

    @Test
    void aPlayerWhoHasPlayedIsNotDeletedButTheirNameMayBe() {
        HttpGraphQlTester owner = as("signup-history");
        UUID group = createGroup(owner);
        UUID played = createMatch(owner, group);
        UUID player = addPlayer(owner, group, "Zenek");
        run(owner, ADD, played, player);
        startedAgo(played, "5 hours");
        UUID ahead = createMatch(owner, group);
        UUID newcomer = addPlayer(owner, group, "Nowy");
        run(owner, ADD, ahead, newcomer);
        String token = run(owner, "mutation($id: UUID!) { invitePlayer(playerId: $id) { token } }", player)
                .path("invitePlayer.token").entity(String.class).get();

        String remove = "mutation($id: UUID!) { removePlayer(playerId: $id) { formerPlayers { displayName } } }";
        run(owner, remove, newcomer).path("removePlayer.formerPlayers").entityList(Object.class).hasSize(0);
        run(owner, remove, player).path("removePlayer.formerPlayers[*].displayName").entityList(String.class)
                .isEqualTo(List.of("Zenek"));
        run(owner, LIST, group).path(NAMES).entityList(String.class).hasSize(0)
                .path("result.past[0].signups[0].name").entity(String.class).isEqualTo("Zenek");
        // The link sent before does not work, not even after the player is back
        run(owner, "mutation($id: UUID!) { restorePlayer(playerId: $id) { id } }", player);
        expectCode(as("signup-history-guest")
                .document("mutation($t: String!) { acceptInvitation(token: $t, displayName: \"Ktoś\") }")
                .variable("t", token).execute(), "INVITATION_INVALID");
        run(owner, remove, player);

        run(owner, "mutation($id: UUID!) { deleteFormerPlayer(playerId: $id) { formerPlayers { id } } }", player)
                .path("deleteFormerPlayer.formerPlayers").entityList(Object.class).hasSize(0);
        run(owner, LIST, group).path("result.past[0].signups").entityList(Object.class).hasSize(1)
                .path("result.past[0].signups[0].name").valueIsNull();
    }

    @Test
    void aDeletedAccountLeavesItsMatchesAndTheNameToo() {
        HttpGraphQlTester owner = as("signup-account");
        UUID group = createGroup(owner);
        HttpGraphQlTester member = member(group, "signup-account-deleted", "PLAYER");
        UUID played = createMatch(owner, group);
        run(member, SIGN_UP, played);
        startedAgo(played, "5 hours");
        UUID ahead = createMatch(owner, group);
        run(member, SIGN_UP, ahead);

        member.document("mutation { deleteAccount(removeNames: true) }").execute().path("deleteAccount").hasValue();

        run(owner, LIST, group).path("result.upcoming[0].signups").entityList(Object.class).hasSize(0)
                .path("result.past[0].signups").entityList(Object.class).hasSize(1)
                .path("result.past[0].signups[0].name").valueIsNull();
        run(owner, "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }", group);
        run(owner, "mutation($id: UUID!) { deleteGroup(groupId: $id) }", group)
                .path("deleteGroup").entity(Boolean.class).isEqualTo(true);
    }

    @Test
    void aMatchWithSignupsIsCalledOffInsteadOfDeletedAndThenNothingInItChanges() {
        HttpGraphQlTester owner = as("signup-cancel");
        UUID group = createGroup(owner);
        HttpGraphQlTester member = member(group, "signup-cancel-member", "PLAYER");
        UUID player = addPlayer(owner, group, "P1");
        UUID match = createMatch(owner, group);
        String delete = "mutation($id: UUID!) { result: deleteGroupMatch(matchId: $id) " + LISTS + " }";
        run(member, SIGN_UP, match);
        run(owner, ADD, match, player);

        expectCode(run(owner, delete, match), "MATCH_HAS_SIGNUPS");
        expectCode(cancel(member, match, null), "ACCESS_DENIED");
        expectCode(cancel(as("signup-cancel-stranger"), match, null), "NOT_FOUND");
        expectCode(cancel(owner, match, "x".repeat(201)), "INVALID_INPUT");

        cancel(owner, match, "  Boisko zalane ")
                .path("result.upcoming[0].cancelledAt").hasValue()
                .path("result.upcoming[0].cancellationReason").entity(String.class).isEqualTo("Boisko zalane")
                .path(NAMES).entityList(String.class).isEqualTo(List.of("signup-cancel-member", "P1"));
        for (String change : List.of(SIGN_UP, WITHDRAW, delete)) {
            expectCode(run(change.equals(delete) ? owner : member, change, match), "MATCH_CANCELLED");
        }
        for (String change : List.of(ADD, REMOVE, UP)) {
            expectCode(run(owner, change, match, player), "MATCH_CANCELLED");
        }
        expectCode(cancel(owner, match, null), "MATCH_CANCELLED");
        expectCode(teams(owner, "drawGroupMatchTeams(matchId: $id)", match), "MATCH_CANCELLED");

        // Leaving works, and a match that did not take place is no history
        run(member, "mutation($id: UUID!) { leaveGroup(groupId: $id) }", group).path("leaveGroup").hasValue();
        startedAgo(match, "5 hours");
        run(owner, "mutation($id: UUID!) { removePlayer(playerId: $id) { formerPlayers { displayName } } }", player)
                .path("removePlayer.formerPlayers[*].displayName").entityList(String.class)
                .isEqualTo(List.of("signup-cancel-member"));
        run(owner, LIST, group).path("result.past[0].signups[*].name").entityList(String.class)
                .isEqualTo(List.of("signup-cancel-member"));
    }

    @Test
    void aMatchIsCalledOffWithoutAReasonAndOnlyBeforeItStarts() {
        HttpGraphQlTester owner = as("signup-cancel-late");
        UUID group = createGroup(owner);
        UUID match = createMatch(owner, group);
        startedAgo(match, "1 minute");
        expectCode(cancel(owner, match, null), "MATCH_STARTED");
        UUID ahead = createMatch(owner, group, 1);
        cancel(owner, ahead, " ").path("result.upcoming[1].cancelledAt").hasValue()
                .path("result.upcoming[1].cancellationReason").valueIsNull();
    }

    @Test
    void anAdminChoosesWhoPicksTheTeamsAmongPlayersWithAccounts() {
        HttpGraphQlTester owner = as("selector-owner");
        UUID group = createGroup(owner);
        HttpGraphQlTester member = member(group, "selector-member", "PLAYER");
        HttpGraphQlTester admin = member(group, "selector-admin", "ADMIN");
        UUID memberId = playerOf(group, "selector-member");
        UUID match = createMatch(owner, group);
        HttpGraphQlTester stranger = as("selector-stranger");
        UUID foreignGroup = createGroup(stranger);
        member(foreignGroup, "selector-foreign", "PLAYER");
        member(foreignGroup, "selector-owner", "ADMIN");

        run(member, LIST_SELECTOR, group).path("result.upcoming[0].selector").valueIsNull();
        // Not signed up for the match
        choose(admin, match, memberId).path("result.upcoming[0].selector.name").entity(String.class)
                .isEqualTo("selector-member")
                .path("result.upcoming[0].selector.me").entity(Boolean.class).isEqualTo(false);
        run(member, LIST_SELECTOR, group).path("result.upcoming[0].selector.me").entity(Boolean.class).isEqualTo(true);

        expectCode(choose(member, match, memberId), "ACCESS_DENIED");
        expectCode(choose(member, match, null), "ACCESS_DENIED");
        expectCode(choose(stranger, match, memberId), "NOT_FOUND");
        expectCode(choose(owner, match, addPlayer(owner, group, "P1")), "PLAYER_WITHOUT_ACCOUNT");
        expectCode(choose(owner, match, playerOf(foreignGroup, "selector-foreign")), "NOT_FOUND");

        // Also at the pitch, unless the match is called off
        startedAgo(match, "1 minute");
        choose(owner, match, null).path("result.upcoming[0].selector").valueIsNull();
        choose(owner, match, memberId).path("result.upcoming[0].selector").hasValue();
        UUID ahead = createMatch(owner, group, 1);
        cancel(owner, ahead, null);
        expectCode(choose(owner, ahead, memberId), "MATCH_CANCELLED");
    }

    @Test
    void whoeverLeavesOrLosesTheAccountPicksNoTeamsAhead() {
        HttpGraphQlTester owner = as("selector-leaving");
        UUID group = createGroup(owner);
        HttpGraphQlTester leaver = member(group, "selector-leaver", "PLAYER");
        member(group, "selector-detached", "PLAYER");
        UUID leaverId = playerOf(group, "selector-leaver");
        UUID detachedId = playerOf(group, "selector-detached");
        UUID started = createMatch(owner, group);
        choose(owner, started, leaverId);
        startedAgo(started, "1 hour");
        UUID ahead = createMatch(owner, group, 1);

        choose(owner, ahead, detachedId).path("result.upcoming[1].selector").hasValue();
        run(owner, ADD, ahead, detachedId);
        run(owner, "mutation($id: UUID!) { detachPlayerAccount(playerId: $id) { id } }", detachedId)
                .path("detachPlayerAccount.id").hasValue();
        run(owner, LIST_SELECTOR, group).path("result.upcoming[1].selector").valueIsNull()
                .path("result.upcoming[1].signups").entityList(Object.class).hasSize(1);

        choose(owner, ahead, leaverId).path("result.upcoming[1].selector").hasValue();
        run(leaver, "mutation($id: UUID!) { leaveGroup(groupId: $id) }", group).path("leaveGroup").hasValue();
        run(owner, LIST_SELECTOR, group).path("result.upcoming[1].selector").valueIsNull()
                .path("result.upcoming[0].selector.name").entity(String.class).isEqualTo("selector-leaver");

        // Never played, so deleted for good; the match stays
        run(owner, "mutation($id: UUID!) { deleteFormerPlayer(playerId: $id) { id } }", leaverId)
                .path("deleteFormerPlayer.id").hasValue();
        run(owner, LIST_SELECTOR, group).path("result.upcoming").entityList(Object.class).hasSize(2)
                .path("result.upcoming[0].selector").valueIsNull();
    }

    @Test
    void theSelectorPicksTheTeamsAndTheGroupSeesThemOncePublished() {
        HttpGraphQlTester owner = as("teams-owner");
        UUID group = createGroup(owner);
        HttpGraphQlTester selector = member(group, "teams-selector", "PLAYER");
        HttpGraphQlTester member = member(group, "teams-member", "PLAYER");
        UUID match = createMatch(owner, group);
        List<UUID> players = fill(owner, group, match);
        UUID ninth = addPlayer(owner, group, "P9");
        run(owner, ADD, match, ninth);
        choose(owner, match, playerOf(group, "teams-selector"));
        String assign = "assignToGroupMatchTeam(matchId: $id, playerId: \"%s\", side: %s)";
        String rename = "renameGroupMatchTeam(matchId: $id, side: AWAY, name: \"%s\")";
        String publish = "publishGroupMatchLineups(matchId: $id, published: %s)";
        String draw = "drawGroupMatchTeams(matchId: $id)";

        teams(selector, assign.formatted(players.get(0), "AWAY"), match)
                .path("result.upcoming[0].signups[0].team").entity(String.class).isEqualTo("AWAY");
        teams(selector, rename.formatted(" Czarni "), match)
                .path("result.upcoming[0].teams[*].side").entityList(String.class).isEqualTo(List.of("HOME", "AWAY"))
                .path("result.upcoming[0].teams[0].name").valueIsNull()
                .path("result.upcoming[0].teams[1].name").entity(String.class).isEqualTo("Czarni");
        expectCode(teams(selector, assign.formatted(ninth, "HOME"), match), "NOT_ON_THE_LIST");
        expectCode(teams(selector, assign.formatted(playerOf(group, "teams-member"), "HOME"), match), "NOT_FOUND");
        expectCode(teams(selector, rename.formatted("x".repeat(31)), match), "INVALID_INPUT");

        run(member, LIST_TEAMS, group).path("result.upcoming[0].teams").entityList(Object.class).hasSize(0)
                .path("result.upcoming[0].signups[0].team").valueIsNull();
        run(owner, LIST_TEAMS, group).path("result.upcoming[0].signups[0].team").hasValue();
        for (String change : List.of(draw, "clearGroupMatchTeams(matchId: $id)", publish.formatted(true),
                rename.formatted("A"), assign.formatted(players.get(0), "HOME"))) {
            expectCode(teams(member, change, match), "ACCESS_DENIED");
            expectCode(teams(as("teams-stranger"), change, match), "NOT_FOUND");
        }

        teams(selector, draw, match).path("result.upcoming[0].signups[*].team").entityList(String.class)
                .satisfies(sides -> assertThat(sides).filteredOn("HOME"::equals).hasSize(4));
        teams(selector, publish.formatted(true), match);
        run(member, LIST_TEAMS, group).path("result.upcoming[0].lineupsPublished").entity(Boolean.class)
                .isEqualTo(true).path("result.upcoming[0].teams").entityList(Object.class).hasSize(2)
                .path("result.upcoming[0].signups[0].team").hasValue();
        // Whoever comes from the waiting list is in no team yet
        run(owner, REMOVE, match, players.get(0));
        run(member, LIST_TEAMS, group).path("result.upcoming[0].signups").entityList(Object.class).hasSize(8)
                .path("result.upcoming[0].signups[7].team").valueIsNull();

        // Also after the kick-off; not the one who no longer is the selector, nor in a closed group
        startedAgo(match, "1 hour");
        teams(selector, "clearGroupMatchTeams(matchId: $id)", match)
                .path("result.upcoming[0].signups[0].team").valueIsNull();
        choose(owner, match, null);
        expectCode(teams(selector, draw, match), "ACCESS_DENIED");
        teams(owner, draw, match).path("result.upcoming[0].signups[0].team").hasValue();
        run(owner, "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }", group).path("closeGroup.id").hasValue();
        expectCode(teams(owner, draw, match), "GROUP_CLOSED");
    }

    @Test
    void theSelectorAndAdminsTypeTheResultInAfterTheKickOff() {
        HttpGraphQlTester owner = as("score-owner");
        UUID group = createGroup(owner);
        HttpGraphQlTester selector = member(group, "score-selector", "PLAYER");
        HttpGraphQlTester member = member(group, "score-member", "PLAYER");
        UUID match = createMatch(owner, group);
        choose(owner, match, playerOf(group, "score-selector"));
        String list = "query($id: UUID!) { result: groupMatches(groupId: $id) "
                + "{ upcoming { score { home away } } past { score { home away } } } }";

        expectCode(score(selector, match, "{ home: 5, away: 3 }"), "MATCH_NOT_STARTED");
        startedAgo(match, "1 hour");
        run(member, list, group).path("result.upcoming[0].score").valueIsNull();
        score(selector, match, "{ home: 5, away: 3 }").path("result.upcoming[0].score.home").entity(Integer.class)
                .isEqualTo(5).path("result.upcoming[0].score.away").entity(Integer.class).isEqualTo(3);
        run(member, list, group).path("result.upcoming[0].score.home").entity(Integer.class).isEqualTo(5);

        expectCode(score(member, match, "{ home: 9, away: 0 }"), "ACCESS_DENIED");
        expectCode(score(as("score-stranger"), match, "{ home: 9, away: 0 }"), "NOT_FOUND");
        expectCode(score(owner, match, "{ home: 100, away: 0 }"), "INVALID_INPUT");
        expectCode(score(owner, match, "{ home: 0, away: -1 }"), "INVALID_INPUT");

        // Corrected also long after, and taken back; 0:0 is a result too
        startedAgo(match, "30 days");
        score(owner, match, "{ home: 0, away: 0 }").path("result.past[0].score.home").entity(Integer.class)
                .isEqualTo(0);
        score(owner, match, "null").path("result.past[0].score").valueIsNull();

        UUID calledOff = createMatch(owner, group);
        cancel(owner, calledOff, null);
        expectCode(score(owner, calledOff, "{ home: 1, away: 0 }"), "MATCH_CANCELLED");
        run(owner, "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }", group).path("closeGroup.id").hasValue();
        expectCode(score(owner, match, "{ home: 1, away: 0 }"), "GROUP_CLOSED");
    }

    @Test
    void theSelectorAndAdminsRecordGoalsAfterTheKickOff() {
        HttpGraphQlTester owner = as("goal-owner");
        UUID group = createGroup(owner);
        HttpGraphQlTester selector = member(group, "goal-selector", "PLAYER");
        HttpGraphQlTester member = member(group, "goal-member", "PLAYER");
        UUID match = createMatch(owner, group);
        choose(owner, match, playerOf(group, "goal-selector"));
        List<UUID> players = fill(owner, group, match);
        UUID waiting = playerOf(group, "goal-member");
        run(member, SIGN_UP, match).path("result.upcoming").hasValue();
        UUID outside = playerOf(group, "goal-selector");
        UUID ania = players.get(0);
        UUID wojtek = players.get(1);

        expectCode(goal(selector, match, "HOME", ania, wojtek, false), "MATCH_NOT_STARTED");
        startedAgo(match, "1 hour");
        goal(selector, match, "HOME", ania, wojtek, false).path("result.upcoming[0].goals[0].scorer.name")
                .entity(String.class).isEqualTo("P1");
        goal(selector, match, "HOME", wojtek, null, true);
        goal(owner, match, "AWAY", wojtek, null, false);
        GraphQlTester.Response seen = run(member, LIST_GOALS, group);
        seen.path("result.upcoming[0].goals[*].side").entityList(String.class)
                .isEqualTo(List.of("HOME", "HOME", "AWAY"));
        seen.path("result.upcoming[0].goals[0].assist.name").entity(String.class).isEqualTo("P2");
        seen.path("result.upcoming[0].goals[1].assist").valueIsNull();
        seen.path("result.upcoming[0].goals[*].ownGoal").entityList(Boolean.class)
                .isEqualTo(List.of(false, true, false));
        seen.path("result.upcoming[0].score").valueIsNull();

        expectCode(goal(owner, match, "HOME", waiting, null, false), "NOT_ON_THE_LIST");
        expectCode(goal(owner, match, "HOME", ania, waiting, false), "NOT_ON_THE_LIST");
        expectCode(goal(owner, match, "HOME", outside, null, false), "NOT_FOUND");
        expectCode(goal(owner, match, "HOME", ania, ania, false), "INVALID_INPUT");
        expectCode(goal(owner, match, "HOME", ania, wojtek, true), "INVALID_INPUT");
        expectCode(goal(member, match, "HOME", ania, null, false), "ACCESS_DENIED");
        expectCode(goal(as("goal-stranger"), match, "HOME", ania, null, false), "NOT_FOUND");

        // Long after too; a goal of another match is not taken back through this one
        startedAgo(match, "30 days");
        UUID own = seen.path("result.upcoming[0].goals[1].id").entity(UUID.class).get();
        UUID other = createMatch(owner, group);
        startedAgo(other, "40 days");
        removeGoal(owner, other, own);
        run(member, LIST_GOALS, group).path("result.past[0].goals").entityList(Object.class).hasSize(3);
        expectCode(removeGoal(member, match, own), "ACCESS_DENIED");
        removeGoal(selector, match, own).path("result.past[0].goals[*].side").entityList(String.class)
                .isEqualTo(List.of("HOME", "AWAY"));
        removeGoal(selector, match, own).path("result.past[0].goals").entityList(Object.class).hasSize(2);

        // Whoever scored is deleted for good: the goal stays, without the name
        run(owner, "mutation($id: UUID!) { removePlayer(playerId: $id) { id } }", ania);
        run(owner, "mutation($id: UUID!) { deleteFormerPlayer(playerId: $id) { id } }", ania);
        run(member, LIST_GOALS, group).path("result.past[0].goals").entityList(Object.class).hasSize(2)
                .path("result.past[0].goals[0].scorer.name").valueIsNull();

        run(owner, "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }", group).path("closeGroup.id").hasValue();
        expectCode(goal(owner, match, "HOME", ania, null, false), "GROUP_CLOSED");
        expectCode(removeGoal(owner, match, own), "GROUP_CLOSED");
        run(owner, "mutation($id: UUID!) { deleteGroup(groupId: $id) }", group)
                .path("deleteGroup").entity(Boolean.class).isEqualTo(true);
    }

    @Test
    void aTeamHasAtMostAsManyGoalsAsAResultMayHave() {
        HttpGraphQlTester owner = as("goal-limit-owner");
        UUID group = createGroup(owner);
        UUID match = createMatch(owner, group);
        UUID scorer = fill(owner, group, match).getFirst();
        startedAgo(match, "1 hour");
        jdbc.sql("""
                INSERT INTO match_event (id, match_id, seq, type, side, player_id, own_goal, created_at, created_by)
                SELECT gen_random_uuid(), m.id, n, 'GOAL', 'HOME', :scorer, FALSE, now(), m.created_by
                FROM match m, generate_series(1, 99) n WHERE m.id = :match""")
                .param("scorer", scorer).param("match", match).update();

        expectCode(goal(owner, match, "HOME", scorer, null, false), "GOAL_LIMIT");
        goal(owner, match, "AWAY", scorer, null, false).path("result.upcoming[0].goals").entityList(Object.class)
                .hasSize(100);
    }

    private static GraphQlTester.Response goal(HttpGraphQlTester user, UUID match, String side, UUID scorer,
            UUID assist, boolean ownGoal) {
        return user.document("mutation($id: UUID!, $side: TeamSide!, $scorer: UUID!, $assist: UUID, $own: Boolean!) "
                        + "{ result: addGroupMatchGoal(matchId: $id, goal: {side: $side, scorerId: $scorer, "
                        + "assistId: $assist, ownGoal: $own}) " + GOALS + " }")
                .variable("id", match).variable("side", side).variable("scorer", scorer).variable("assist", assist)
                .variable("own", ownGoal).execute();
    }

    private static GraphQlTester.Response removeGoal(HttpGraphQlTester user, UUID match, UUID goal) {
        return user.document("mutation($id: UUID!, $goal: UUID!) "
                        + "{ result: removeGroupMatchGoal(matchId: $id, goalId: $goal) " + GOALS + " }")
                .variable("id", match).variable("goal", goal).execute();
    }

    private static GraphQlTester.Response score(HttpGraphQlTester user, UUID match, String score) {
        return run(user, "mutation($id: UUID!) { result: setGroupMatchScore(matchId: $id, score: " + score
                + ") { upcoming { score { home away } } past { score { home away } } } }", match);
    }

    @Test
    void theNearestMatchIsFoundAmongAllGroupsAfterThoseCalledOff() {
        String nearest = "{ result: nearestMatches "
                + "{ groupId groupName match { id cancelledAt signups { name me } } } }";
        HttpGraphQlTester owner = as("nearest-owner");
        UUID first = createGroup(owner);
        UUID second = createGroup(owner);
        HttpGraphQlTester member = member(first, "nearest-member", "PLAYER");
        run(member, nearest).path("result").entityList(Object.class).hasSize(0);
        UUID later = createMatch(owner, first);
        UUID sooner = createMatch(owner, second);
        startsIn(sooner, "1 day");

        // Only in one's own groups
        run(member, nearest).path("result[*].match.id").entityList(UUID.class).isEqualTo(List.of(later))
                .path("result[0].groupId").entity(UUID.class).isEqualTo(first)
                .path("result[0].groupName").entity(String.class).isEqualTo("Z meczami");
        run(owner, nearest).path("result[*].match.id").entityList(UUID.class).isEqualTo(List.of(sooner));

        // Called off: shown only to those who signed up
        cancel(owner, sooner, null);
        run(owner, nearest).path("result[*].match.id").entityList(UUID.class).isEqualTo(List.of(later));
        UUID calledOff = createMatch(owner, first, 1);
        startsIn(calledOff, "2 days");
        run(member, SIGN_UP, calledOff);
        cancel(owner, calledOff, null);
        run(member, nearest).path("result[*].match.id").entityList(UUID.class)
                .isEqualTo(List.of(calledOff, later)).path("result[0].match.cancelledAt").hasValue()
                .path("result[0].match.signups[0].me").entity(Boolean.class).isEqualTo(true);
        run(owner, nearest).path("result[*].match.id").entityList(UUID.class).isEqualTo(List.of(later));

        // Started: still the nearest for those who play, for a while
        UUID started = createMatch(owner, first, 2);
        run(member, SIGN_UP, started);
        startedAgo(started, "1 hour");
        run(member, nearest).path("result[*].match.id").entityList(UUID.class).isEqualTo(List.of(started));
        run(owner, nearest).path("result[*].match.id").entityList(UUID.class).isEqualTo(List.of(later));
        startedAgo(started, "4 hours");
        run(member, nearest).path("result[1].match.id").entity(UUID.class).isEqualTo(later);

        run(owner, "mutation($id: UUID!) { closeGroup(groupId: $id) { id } }", first).path("closeGroup.id").hasValue();
        run(member, nearest).path("result").entityList(Object.class).hasSize(0);
        expectCode(run(graphQl, nearest), "UNAUTHENTICATED");
    }

    private void startsIn(UUID match, String time) {
        jdbc.sql("""
                UPDATE match SET starts_at = now() + CAST(:time AS interval),
                                 signup_deadline = now() + CAST(:time AS interval) WHERE id = :id""")
                .param("time", time).param("id", match).update();
    }

    private static GraphQlTester.Response teams(HttpGraphQlTester user, String change, UUID match) {
        return run(user, "mutation($id: UUID!) { result: " + change + " " + TEAMS + " }", match);
    }

    private static GraphQlTester.Response choose(HttpGraphQlTester user, UUID match, UUID player) {
        return user.document("mutation($id: UUID!, $player: UUID) "
                        + "{ result: chooseGroupMatchSelector(matchId: $id, playerId: $player) " + SELECTORS + " }")
                .variable("id", match).variable("player", player).execute();
    }

    private UUID playerOf(UUID group, String name) {
        return jdbc.sql("SELECT id FROM player WHERE group_id = :group AND display_name = :name")
                .param("group", group).param("name", name).query(UUID.class).single();
    }

    private static GraphQlTester.Response cancel(HttpGraphQlTester user, UUID match, String reason) {
        return user.document("""
                        mutation($id: UUID!, $reason: String) { result: cancelGroupMatch(matchId: $id, reason: $reason) {
                            upcoming { cancelledAt cancellationReason signups { name } } } }""")
                .variable("id", match).variable("reason", reason).execute();
    }

    /** Eight players without accounts, as many as there are places. */
    private static List<UUID> fill(HttpGraphQlTester owner, UUID group, UUID match) {
        return java.util.stream.IntStream.rangeClosed(1, 8).mapToObj(number -> {
            UUID player = addPlayer(owner, group, "P" + number);
            run(owner, ADD, match, player).path("result.upcoming").hasValue();
            return player;
        }).toList();
    }

    private static UUID addPlayer(HttpGraphQlTester owner, UUID group, String name) {
        return owner.document("""
                        mutation($id: UUID!, $name: String!) {
                            addPlayer(groupId: $id, input: {displayName: $name}) { players { id } } }""")
                .variable("id", group).variable("name", name).execute()
                .path("addPlayer.players[*].id").entityList(UUID.class).get().getLast();
    }

    /** Four a side, eight places; the only one ahead. */
    private static UUID createMatch(HttpGraphQlTester owner, UUID group) {
        return createMatch(owner, group, 0);
    }

    /** @param index where the match is then on the list of those ahead */
    private static UUID createMatch(HttpGraphQlTester owner, UUID group, int index) {
        return owner.document("""
                        mutation($id: UUID!, $date: Date!) { createGroupMatch(groupId: $id, input: {
                            date: $date, time: "20:00", venue: "Orlik", playersPerTeam: 4, withGoalkeeper: true,
                            signupLimit: 8, signupsEndHoursBefore: 1}) { upcoming { id } } }""")
                .variable("id", group).variable("date", LocalDate.now(PlatformTime.ZONE).plusDays(3).toString())
                .execute().path("createGroupMatch.upcoming[" + index + "].id").entity(UUID.class).get();
    }

    private UUID groupOf(UUID player) {
        return jdbc.sql("SELECT group_id FROM player WHERE id = :id").param("id", player).query(UUID.class).single();
    }

    private void startedAgo(UUID match, String ago) {
        jdbc.sql("""
                UPDATE match SET starts_at = now() - CAST(:ago AS interval),
                                 signup_deadline = now() - CAST(:ago AS interval) WHERE id = :id""")
                .param("ago", ago).param("id", match).update();
    }

    private static GraphQlTester.Response run(HttpGraphQlTester user, String document, UUID match, UUID player) {
        return user.document(document).variable("id", match).variable("player", player).execute();
    }

    private static GraphQlTester.Response run(HttpGraphQlTester user, String document, UUID id) {
        return user.document(document).variable("id", id).execute();
    }

    private static GraphQlTester.Response run(HttpGraphQlTester user, String document) {
        return user.document(document).execute();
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
                VALUES (gen_random_uuid(), :group, :account, :sub, :role, now(), 'ACTIVE',
                        now(), :account, now(), :account, 0, FALSE)""")
                .param("group", group).param("account", account).param("role", role).param("sub", sub).update();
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
