package pl.net.orlik.match.graphql;

import static pl.net.orlik.common.UserText.Kind.LINE;
import static pl.net.orlik.common.UserText.Kind.LINES;
import static pl.net.orlik.common.UserText.Kind.NAME;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.AllowedText;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.match.TeamSide;
import pl.net.orlik.match.internal.GoalDetails;
import pl.net.orlik.match.internal.GroupMatchDetails;
import pl.net.orlik.match.internal.GroupMatchList;
import pl.net.orlik.match.internal.GroupMatchView;
import pl.net.orlik.match.internal.GroupMatches;
import pl.net.orlik.match.internal.NearestMatch;
import pl.net.orlik.match.internal.Score;

/** {@code match.graphqls}. */
@Controller
class GroupMatchController {

    private final GroupMatches matches;

    GroupMatchController(GroupMatches matches) {
        this.matches = matches;
    }

    record GroupMatchInput(
            @NotNull LocalDate date,
            @NotNull LocalTime time,
            UUID pitchId,
            @Size(max = 120) @AllowedText(LINE) String venue,
            @Min(4) @Max(11) int playersPerTeam,
            boolean withGoalkeeper,
            @Min(8) @Max(50) int signupLimit,
            @Min(0) @Max(168) int signupsEndHoursBefore,
            @Size(max = 500) @AllowedText(LINES) String note) {

        /** Either a pitch or a typed place. */
        @AssertTrue
        boolean isOnePlace() {
            return (pitchId == null) != (venue == null || venue.isBlank());
        }

        GroupMatchDetails details() {
            return new GroupMatchDetails(date, time, pitchId, venue, playersPerTeam, withGoalkeeper, signupLimit,
                    signupsEndHoursBefore, note);
        }
    }

    record GroupMatchScoreInput(@Min(0) @Max(99) int home, @Min(0) @Max(99) int away) {
    }

    record GroupMatchGoalInput(@NotNull TeamSide side, @NotNull UUID scorerId, UUID assistId, boolean ownGoal) {

        @AssertTrue
        boolean isAssistPossible() {
            return assistId == null || (!ownGoal && !assistId.equals(scorerId));
        }
    }

    @QueryMapping
    GroupMatchList groupMatches(@Argument UUID groupId, @AuthenticationPrincipal CurrentAccount account) {
        return matches.inGroup(groupId, account);
    }

    @QueryMapping
    List<NearestMatch> nearestMatches(@AuthenticationPrincipal CurrentAccount account) {
        return matches.nearest(account);
    }

    @MutationMapping
    GroupMatchList createGroupMatch(@Argument UUID groupId, @Argument @Valid GroupMatchInput input,
                                    @AuthenticationPrincipal CurrentAccount account) {
        return matches.create(groupId, input.details(), account);
    }

    @MutationMapping
    GroupMatchList updateGroupMatch(@Argument UUID matchId, @Argument @Valid GroupMatchInput input,
                                    @AuthenticationPrincipal CurrentAccount account) {
        return matches.update(matchId, input.details(), account);
    }

    @MutationMapping
    GroupMatchList cancelGroupMatch(@Argument UUID matchId,
                                    @Argument @Size(max = 200) @AllowedText(LINES) String reason,
                                    @AuthenticationPrincipal CurrentAccount account) {
        return matches.cancel(matchId, reason, account);
    }

    @MutationMapping
    GroupMatchList deleteGroupMatch(@Argument UUID matchId, @AuthenticationPrincipal CurrentAccount account) {
        return matches.delete(matchId, account);
    }

    @MutationMapping
    GroupMatchList signUpForGroupMatch(@Argument UUID matchId, @AuthenticationPrincipal CurrentAccount account) {
        return matches.signUp(matchId, account);
    }

    @MutationMapping
    GroupMatchList withdrawFromGroupMatch(@Argument UUID matchId, @AuthenticationPrincipal CurrentAccount account) {
        return matches.withdraw(matchId, account);
    }

    @MutationMapping
    GroupMatchList addToGroupMatch(@Argument UUID matchId, @Argument UUID playerId,
                                   @AuthenticationPrincipal CurrentAccount account) {
        return matches.addPlayer(matchId, playerId, account);
    }

    @MutationMapping
    GroupMatchList removeFromGroupMatch(@Argument UUID matchId, @Argument UUID playerId,
                                        @AuthenticationPrincipal CurrentAccount account) {
        return matches.removePlayer(matchId, playerId, account);
    }

    @MutationMapping
    GroupMatchList moveInGroupMatch(@Argument UUID matchId, @Argument UUID playerId, @Argument boolean ontoList,
                                    @AuthenticationPrincipal CurrentAccount account) {
        return matches.movePlayer(matchId, playerId, ontoList, account);
    }

    @MutationMapping
    GroupMatchList chooseGroupMatchSelector(@Argument UUID matchId, @Argument UUID playerId,
                                            @AuthenticationPrincipal CurrentAccount account) {
        return matches.chooseSelector(matchId, playerId, account);
    }

    @MutationMapping
    GroupMatchList assignToGroupMatchTeam(@Argument UUID matchId, @Argument UUID playerId, @Argument TeamSide side,
                                          @AuthenticationPrincipal CurrentAccount account) {
        return matches.assignToTeam(matchId, playerId, side, account);
    }

    @MutationMapping
    GroupMatchList drawGroupMatchTeams(@Argument UUID matchId, @AuthenticationPrincipal CurrentAccount account) {
        return matches.drawTeams(matchId, account);
    }

    @MutationMapping
    GroupMatchList clearGroupMatchTeams(@Argument UUID matchId, @AuthenticationPrincipal CurrentAccount account) {
        return matches.clearTeams(matchId, account);
    }

    @MutationMapping
    GroupMatchList renameGroupMatchTeam(@Argument UUID matchId, @Argument @NotNull TeamSide side,
                                        @Argument @Size(max = 30) @AllowedText(NAME) String name,
                                        @AuthenticationPrincipal CurrentAccount account) {
        return matches.renameTeam(matchId, side, name, account);
    }

    @MutationMapping
    GroupMatchList publishGroupMatchLineups(@Argument UUID matchId, @Argument boolean published,
                                            @AuthenticationPrincipal CurrentAccount account) {
        return matches.publishLineups(matchId, published, account);
    }

    @MutationMapping
    GroupMatchList setGroupMatchScore(@Argument UUID matchId, @Argument @Valid GroupMatchScoreInput score,
                                      @AuthenticationPrincipal CurrentAccount account) {
        return matches.setScore(matchId, score == null ? null : new Score(score.home(), score.away()), account);
    }

    @MutationMapping
    GroupMatchList addGroupMatchGoal(@Argument UUID matchId, @Argument @Valid GroupMatchGoalInput goal,
                                     @AuthenticationPrincipal CurrentAccount account) {
        return matches.addGoal(matchId, new GoalDetails(goal.side(), goal.scorerId(), goal.assistId(),
                goal.ownGoal()), account);
    }

    @MutationMapping
    GroupMatchList removeGroupMatchGoal(@Argument UUID matchId, @Argument UUID goalId,
                                        @AuthenticationPrincipal CurrentAccount account) {
        return matches.removeGoal(matchId, goalId, account);
    }

    @SchemaMapping(typeName = "GroupMatch")
    OffsetDateTime startsAt(GroupMatchView groupMatch) {
        return inPlatformTime(groupMatch.startsAt());
    }

    @SchemaMapping(typeName = "GroupMatch")
    OffsetDateTime signupDeadline(GroupMatchView groupMatch) {
        return inPlatformTime(groupMatch.signupDeadline());
    }

    @SchemaMapping(typeName = "GroupMatch")
    OffsetDateTime cancelledAt(GroupMatchView groupMatch) {
        return groupMatch.cancelledAt() == null ? null : inPlatformTime(groupMatch.cancelledAt());
    }

    private static OffsetDateTime inPlatformTime(Instant time) {
        return time.atZone(PlatformTime.ZONE).toOffsetDateTime();
    }
}
