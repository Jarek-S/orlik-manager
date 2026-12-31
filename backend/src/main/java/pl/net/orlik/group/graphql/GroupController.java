package pl.net.orlik.group.graphql;

import static pl.net.orlik.common.UserText.Kind.LINE;
import static pl.net.orlik.common.UserText.Kind.NAME;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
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
import pl.net.orlik.group.internal.FormerPlayerView;
import pl.net.orlik.group.internal.GroupView;
import pl.net.orlik.group.internal.Groups;
import pl.net.orlik.group.internal.PlayerDetails;
import pl.net.orlik.group.internal.PlayerView;

/** {@code group.graphqls}: groups of the signed-in user. */
@Controller
class GroupController {

    private final Groups groups;

    GroupController(Groups groups) {
        this.groups = groups;
    }

    record CreateGroupInput(
            @NotBlank @Size(max = 60) @AllowedText(LINE) String name,
            @NotBlank @Size(max = 40) @AllowedText(NAME) String ownerName) {
    }

    record PlayerInput(
            @NotBlank @Size(max = 40) @AllowedText(NAME) String displayName,
            @Min(1) @Max(99) Integer shirtNumber,
            @Valid PlayerDetailsInput details) {
    }

    /** A birth year in the future is refused by {@link Groups}. */
    record PlayerDetailsInput(
            @Min(1900) @Max(2100) Integer birthYear,
            @Min(100) @Max(250) Integer heightCm,
            @Min(20) @Max(250) Integer weightKg) {

        static PlayerDetails toDetails(PlayerDetailsInput input) {
            return input == null ? null : new PlayerDetails(input.birthYear, input.heightCm, input.weightKg);
        }
    }

    @QueryMapping
    List<GroupView> myGroups(@AuthenticationPrincipal CurrentAccount account) {
        return groups.mine(account);
    }

    @QueryMapping
    GroupView group(@Argument UUID id, @AuthenticationPrincipal CurrentAccount account) {
        return groups.find(id, account);
    }

    @MutationMapping
    GroupView createGroup(@Argument @Valid CreateGroupInput input, @AuthenticationPrincipal CurrentAccount account) {
        return groups.create(input.name(), input.ownerName(), account);
    }

    @MutationMapping
    GroupView addPlayer(@Argument UUID groupId, @Argument @Valid PlayerInput input,
                        @AuthenticationPrincipal CurrentAccount account) {
        return groups.addPlayer(groupId, input.displayName(), input.shirtNumber(),
                PlayerDetailsInput.toDetails(input.details()), account);
    }

    @MutationMapping
    GroupView updatePlayer(@Argument UUID playerId, @Argument @Valid PlayerInput input, @Argument Boolean shareDetails,
                           @AuthenticationPrincipal CurrentAccount account) {
        return groups.updatePlayer(playerId, input.displayName(), input.shirtNumber(),
                PlayerDetailsInput.toDetails(input.details()), shareDetails, account);
    }

    @MutationMapping
    GroupView removePlayer(@Argument UUID playerId, @AuthenticationPrincipal CurrentAccount account) {
        return groups.removePlayer(playerId, account);
    }

    @MutationMapping
    GroupView detachPlayerAccount(@Argument UUID playerId, @AuthenticationPrincipal CurrentAccount account) {
        return groups.detachAccount(playerId, account);
    }

    @MutationMapping
    GroupView setAdmin(@Argument UUID playerId, @Argument boolean admin,
                       @AuthenticationPrincipal CurrentAccount account) {
        return groups.setAdmin(playerId, admin, account);
    }

    @MutationMapping
    GroupView handOverGroup(@Argument UUID playerId, @AuthenticationPrincipal CurrentAccount account) {
        return groups.handOver(playerId, account);
    }

    @MutationMapping
    boolean leaveGroup(@Argument UUID groupId, @AuthenticationPrincipal CurrentAccount account) {
        groups.leave(groupId, account);
        return true;
    }

    @MutationMapping
    GroupView closeGroup(@Argument UUID groupId, @AuthenticationPrincipal CurrentAccount account) {
        return groups.close(groupId, account);
    }

    @MutationMapping
    GroupView reopenGroup(@Argument UUID groupId, @AuthenticationPrincipal CurrentAccount account) {
        return groups.reopen(groupId, account);
    }

    @MutationMapping
    boolean deleteGroup(@Argument UUID groupId, @AuthenticationPrincipal CurrentAccount account) {
        groups.delete(groupId, account);
        return true;
    }

    @MutationMapping
    GroupView restorePlayer(@Argument UUID playerId, @AuthenticationPrincipal CurrentAccount account) {
        return groups.restorePlayer(playerId, account);
    }

    @MutationMapping
    GroupView deleteFormerPlayer(@Argument UUID playerId, @AuthenticationPrincipal CurrentAccount account) {
        return groups.deleteFormerPlayer(playerId, account);
    }

    @SchemaMapping(typeName = "Group", field = "formerPlayers")
    List<FormerPlayerView> formerPlayers(GroupView group, @AuthenticationPrincipal CurrentAccount account) {
        return groups.formerPlayers(group.id(), account);
    }

    @SchemaMapping(typeName = "Group", field = "closedAt")
    OffsetDateTime closedAt(GroupView group) {
        return group.closedAt() == null ? null : inPlatformTime(group.closedAt());
    }

    @SchemaMapping(typeName = "FormerPlayer", field = "leftAt")
    OffsetDateTime leftAt(FormerPlayerView player) {
        return inPlatformTime(player.leftAt());
    }

    @SchemaMapping(typeName = "Group", field = "players")
    List<PlayerView> players(GroupView group, @AuthenticationPrincipal CurrentAccount account) {
        return groups.players(group.id(), account);
    }

    private static OffsetDateTime inPlatformTime(Instant time) {
        return time.atZone(PlatformTime.ZONE).toOffsetDateTime();
    }
}
