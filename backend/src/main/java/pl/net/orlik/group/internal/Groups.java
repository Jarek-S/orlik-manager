package pl.net.orlik.group.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.group.GroupAccess;
import pl.net.orlik.group.GroupErrorCode;
import pl.net.orlik.group.GroupRole;

/** What a signed-in user can do with groups; who may do it is up to {@link GroupAccess}. */
@Service
@Transactional
public class Groups {

    /** Far more than any real group; keeps one account from filling the database. */
    static final int MAX_PLAYERS = 100;

    private final GroupRepository groups;
    private final PlayerRepository players;
    private final GroupAccess access;
    private final Clock clock;

    Groups(GroupRepository groups, PlayerRepository players, GroupAccess access, Clock clock) {
        this.groups = groups;
        this.players = players;
        this.access = access;
        this.clock = clock;
    }

    /** Anyone signed in may create a group; they become its owner and first player. */
    public GroupView create(String name, String ownerName, CurrentAccount account) {
        Instant now = Instant.now(clock);
        Group group = groups.save(new Group(name, account.id(), now));
        players.save(Player.owner(group, account.id(), ownerName, now));
        return new GroupView(group.getId(), group.getName(), GroupRole.OWNER);
    }

    @Transactional(readOnly = true)
    public List<GroupView> mine(CurrentAccount account) {
        return players.findWithGroups(account.id()).stream()
                .map(player -> new GroupView(player.getGroup().getId(), player.getGroup().getName(), player.getRole()))
                .toList();
    }

    @Transactional(readOnly = true)
    public GroupView find(UUID groupId, CurrentAccount account) {
        GroupRole role = access.requireView(groupId, account).orElse(null);
        Group group = groups.findById(groupId)
                .orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
        return new GroupView(group.getId(), group.getName(), role);
    }

    @Transactional(readOnly = true)
    public List<PlayerView> players(UUID groupId, CurrentAccount account) {
        access.requireView(groupId, account);
        return players.findInGroup(groupId).stream()
                .map(player -> new PlayerView(player.getId(), player.getDisplayName(),
                        player.getShirtNumber(), player.getRole(), player.belongsTo(account.id()),
                        player.hasAccount()))
                .toList();
    }

    /** An admin adds somebody without an account. */
    public GroupView addPlayer(UUID groupId, String displayName, Integer shirtNumber, CurrentAccount account) {
        access.requireManage(groupId, account);
        if (players.countInGroup(groupId) >= MAX_PLAYERS) {
            throw new DomainException(GroupErrorCode.GROUP_FULL, Map.of("max", MAX_PLAYERS));
        }
        players.save(Player.managed(groups.getReferenceById(groupId), displayName, shirtNumber, account.id(),
                Instant.now(clock)));
        return find(groupId, account);
    }

    /** An admin corrects anybody's profile, also of a player with an account. */
    public GroupView updatePlayer(UUID playerId, String displayName, Integer shirtNumber, CurrentAccount account) {
        Player player = managedBy(account, playerId);
        player.change(displayName, shirtNumber, account.id(), Instant.now(clock));
        return find(player.getGroup().getId(), account);
    }

    /** An admin removes somebody without an account; for good, as nothing refers to a player yet. */
    public GroupView removePlayer(UUID playerId, CurrentAccount account) {
        Player player = managedBy(account, playerId);
        if (player.hasAccount()) {
            throw new DomainException(GroupErrorCode.PLAYER_HAS_ACCOUNT);
        }
        players.delete(player);
        return find(player.getGroup().getId(), account);
    }

    /**
     * Undoes joining by the wrong person: the profile stays on the list, without an account, and they lose access to
     * the group. Who may do it: {@link GroupAccess#requireTakeOut}. Nothing changes for a player without an account.
     */
    public GroupView detachAccount(UUID playerId, CurrentAccount account) {
        Player player = managedBy(account, playerId);
        UUID groupId = player.getGroup().getId();
        access.requireTakeOut(groupId, player.getRole(), account);
        if (player.hasAccount()) {
            player.detachAccount(account.id(), Instant.now(clock));
        }
        return find(groupId, account);
    }

    /** The player, if the account runs their group; a stranger gets the same answer as for one who does not exist. */
    private Player managedBy(CurrentAccount account, UUID playerId) {
        Player player = players.findById(playerId)
                .orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
        access.requireManage(player.getGroup().getId(), account);
        return player;
    }
}
