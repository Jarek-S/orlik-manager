package pl.net.orlik.group.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.group.GroupAccess;
import pl.net.orlik.group.GroupRole;

/** What a signed-in user can do with groups; who may do it is up to {@link GroupAccess}. */
@Service
@Transactional
public class Groups {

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
                .map(player -> new PlayerView(player.getId(), player.getDisplayName(), player.getRole(),
                        player.belongsTo(account.id())))
                .toList();
    }
}
