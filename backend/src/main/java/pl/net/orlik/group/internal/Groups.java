package pl.net.orlik.group.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.AccountDeleted;
import pl.net.orlik.account.Accounts;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.group.GroupAccess;
import pl.net.orlik.group.GroupClosed;
import pl.net.orlik.group.GroupErrorCode;
import pl.net.orlik.group.GroupRole;
import pl.net.orlik.group.PlayerHistory;
import pl.net.orlik.group.PlayerDetached;
import pl.net.orlik.group.PlayersLeave;

/** What a signed-in user can do with groups; who may do it is up to {@link GroupAccess}. */
@Service
@Transactional
public class Groups {

    /** Far more than any real group; keeps one account from filling the database. */
    static final int MAX_PLAYERS = 100;

    private final GroupRepository groups;
    private final PlayerRepository players;
    private final GroupAccess access;
    private final Accounts accounts;
    private final ObjectProvider<PlayerHistory> histories;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    Groups(GroupRepository groups, PlayerRepository players, GroupAccess access, Accounts accounts,
           ObjectProvider<PlayerHistory> histories, ApplicationEventPublisher events, Clock clock) {
        this.groups = groups;
        this.players = players;
        this.access = access;
        this.accounts = accounts;
        this.histories = histories;
        this.events = events;
        this.clock = clock;
    }

    /** Anyone signed in may create a group; they become its owner and first player. */
    public GroupView create(String name, String ownerName, CurrentAccount account) {
        accounts.requireActive(account);
        Instant now = Instant.now(clock);
        Group group = groups.save(new Group(name, account.id(), now));
        players.save(Player.owner(group, account.id(), ownerName, now));
        return GroupView.of(group, GroupRole.OWNER);
    }

    @Transactional(readOnly = true)
    public List<GroupView> mine(CurrentAccount account) {
        return players.findWithGroups(account.id()).stream()
                .map(player -> GroupView.of(player.getGroup(), player.getRole()))
                .toList();
    }

    @Transactional(readOnly = true)
    public GroupView find(UUID groupId, CurrentAccount account) {
        GroupRole role = access.requireView(groupId, account).orElse(null);
        Group group = groups.findById(groupId)
                .orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
        return GroupView.of(group, role);
    }

    @Transactional(readOnly = true)
    public List<PlayerView> players(UUID groupId, CurrentAccount account) {
        Optional<GroupRole> role = access.requireView(groupId, account);
        return players.findInGroup(groupId).stream().map(player -> view(player, role, account)).toList();
    }

    private PlayerView view(Player player, Optional<GroupRole> viewer, CurrentAccount account) {
        boolean own = player.belongsTo(account.id());
        PlayerDetailsView details = access.seesDetails(viewer, own, player.isDetailsShared())
                ? PlayerDetailsView.of(player.getDetails(), player.isDetailsShared()) : null;
        return new PlayerView(player.getId(), player.getDisplayName(), player.getShirtNumber(), player.getRole(), own,
                player.hasAccount(), details);
    }

    /** Those who left or were removed; {@code null} for anyone who does not run the group. */
    @Transactional(readOnly = true)
    public List<FormerPlayerView> formerPlayers(UUID groupId, CurrentAccount account) {
        if (!access.manages(groupId, account)) {
            return null;
        }
        return players.findFormer(groupId).stream()
                .map(player -> new FormerPlayerView(player.getId(), player.getDisplayName(),
                        player.getShirtNumber(), player.getLeftAt()))
                .toList();
    }

    /**
     * An admin adds somebody without an account.
     *
     * @param details {@code null}: none given
     */
    public GroupView addPlayer(UUID groupId, String displayName, Integer shirtNumber, PlayerDetails details,
                               CurrentAccount account) {
        access.requireChange(groupId, account);
        requirePlace(groupId);
        Instant now = Instant.now(clock);
        Player player = Player.managed(groups.getReferenceById(groupId), displayName, shirtNumber, account.id(), now);
        if (details != null) {
            requireBorn(details);
            player.changeDetails(details, account.id(), now);
        }
        players.save(player);
        return find(groupId, account);
    }

    /**
     * People with accounts correct their own profile, an admin anybody's.
     *
     * @param details      {@code null}: unchanged
     * @param shareDetails whether the whole group sees the details, only for one's own profile
     *                     ({@code ACCESS_DENIED}); {@code null}: unchanged
     */
    public GroupView updatePlayer(UUID playerId, String displayName, Integer shirtNumber, PlayerDetails details,
                                  Boolean shareDetails, CurrentAccount account) {
        // Locked: somebody whose account is being detached at the same moment is no longer the profile's owner
        Player player = players.findLocked(playerId)
                .orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
        boolean own = player.belongsTo(account.id());
        access.requireProfileChange(player.getGroup().getId(), own, account);
        if (shareDetails != null && !own) {
            throw new DomainException(CommonErrorCode.ACCESS_DENIED);
        }
        Instant now = Instant.now(clock);
        player.change(displayName, shirtNumber, account.id(), now);
        if (details != null) {
            requireBorn(details);
            player.changeDetails(details, account.id(), now);
        }
        if (shareDetails != null) {
            player.shareDetails(shareDetails, now);
        }
        return find(player.getGroup().getId(), account);
    }

    /**
     * Takes a player off the list; who may do it: {@link GroupAccess#requireTakeOut}. Somebody with an account loses
     * access and their profile waits among the former players, like that of a player without an account who has
     * played; one without any history is deleted for good.
     */
    public GroupView removePlayer(UUID playerId, CurrentAccount account) {
        Player player = managedBy(account, playerId);
        UUID groupId = player.getGroup().getId();
        access.requireTakeOut(groupId, player.getRole(), account);
        events.publishEvent(new PlayersLeave(List.of(playerId)));
        if (player.hasAccount() || hasHistory(player)) {
            player.leave(account.id(), Instant.now(clock));
        } else {
            players.delete(player);
        }
        return find(groupId, account);
    }

    /** The signed-in user leaves the group, also a closed one; not the owner, who hands it over first. */
    public void leave(UUID groupId, CurrentAccount account) {
        Player player = players.findOwnLocked(groupId, account.id())
                .orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
        if (player.getRole() == GroupRole.OWNER) {
            throw new DomainException(GroupErrorCode.OWNER_CANNOT_LEAVE);
        }
        events.publishEvent(new PlayersLeave(List.of(player.getId())));
        player.leave(account.id(), Instant.now(clock));
    }

    /**
     * Somebody deletes their account: they leave every group, also a closed one, or have their profiles deleted (see
     * {@link #deleteForGood}). In the deleting transaction: the owner of a group cannot do it, and then nothing changes.
     */
    @EventListener
    void on(AccountDeleted deleted) {
        List<Player> own = players.findAllOwnLocked(deleted.accountId());
        if (own.stream().anyMatch(player -> player.getRole() == GroupRole.OWNER)) {
            throw new DomainException(GroupErrorCode.OWNS_GROUP);
        }
        events.publishEvent(new PlayersLeave(own.stream().map(Player::getId).toList()));
        if (deleted.removeNames()) {
            own.forEach(player -> deleteForGood(player, deleted.accountId()));
        } else {
            Instant now = Instant.now(clock);
            own.forEach(player -> player.leave(deleted.accountId(), now));
        }
    }

    /** The owner makes a member an admin, or an ordinary player again; not themselves. */
    public GroupView setAdmin(UUID playerId, boolean admin, CurrentAccount account) {
        Player player = ownedBy(account, playerId);
        if (player.getRole() == GroupRole.OWNER) {
            throw new DomainException(CommonErrorCode.ACCESS_DENIED);
        }
        if (!player.hasAccount()) {
            throw new DomainException(GroupErrorCode.PLAYER_WITHOUT_ACCOUNT);
        }
        player.changeRole(admin ? GroupRole.ADMIN : GroupRole.PLAYER, account.id(), Instant.now(clock));
        return find(player.getGroup().getId(), account);
    }

    /** The owner hands the group over to one of its admins and stays as an admin. */
    public GroupView handOver(UUID playerId, CurrentAccount account) {
        Player successor = ownedBy(account, playerId);
        UUID groupId = successor.getGroup().getId();
        // Read again under a lock: of two handovers at once, the second finds the owner already changed
        Player owner = players.findOwnLocked(groupId, account.id())
                .filter(own -> own.getRole() == GroupRole.OWNER)
                .orElseThrow(() -> new DomainException(CommonErrorCode.ACCESS_DENIED));
        if (successor.getRole() != GroupRole.ADMIN) {
            throw new DomainException(GroupErrorCode.NOT_AN_ADMIN);
        }
        Instant now = Instant.now(clock);
        owner.changeRole(GroupRole.ADMIN, account.id(), now);
        // The database allows one owner at every moment, so the old one steps down first
        players.flush();
        successor.changeRole(GroupRole.OWNER, account.id(), now);
        return find(groupId, account);
    }

    /** The owner closes the group: its members still see it, but nothing in it changes. Invitations are cancelled. */
    public GroupView close(UUID groupId, CurrentAccount account) {
        Group group = ownedLocked(groupId, account);
        if (!group.isClosed()) {
            group.close(account.id(), Instant.now(clock));
            events.publishEvent(new GroupClosed(groupId, players.findIdsWithoutAccount(groupId)));
        }
        return GroupView.of(group, GroupRole.OWNER);
    }

    /** The owner opens a closed group again; cancelled invitations stay cancelled. */
    public GroupView reopen(UUID groupId, CurrentAccount account) {
        Group group = ownedLocked(groupId, account);
        if (group.isClosed()) {
            group.reopen(account.id(), Instant.now(clock));
        }
        return GroupView.of(group, GroupRole.OWNER);
    }

    /** The owner deletes a closed group for good, with everybody's profiles in it; people's accounts stay. */
    public void delete(UUID groupId, CurrentAccount account) {
        access.requireOwner(groupId, account);
        List<Player> everybody = players.findAllLocked(groupId);
        Group group = ownedLocked(groupId, account);
        if (!group.isClosed()) {
            throw new DomainException(GroupErrorCode.GROUP_NOT_CLOSED);
        }
        players.deleteAll(everybody);
        groups.delete(group);
    }

    /** An admin puts a former player back on the list, without an account. */
    public GroupView restorePlayer(UUID playerId, CurrentAccount account) {
        Player player = formerManagedBy(account, playerId);
        UUID groupId = player.getGroup().getId();
        requirePlace(groupId);
        player.restore(account.id(), Instant.now(clock));
        return find(groupId, account);
    }

    /** An admin deletes a former player for good; see {@link #deleteForGood}. */
    public GroupView deleteFormerPlayer(UUID playerId, CurrentAccount account) {
        Player player = formerManagedBy(account, playerId);
        deleteForGood(player, account.id());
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
            events.publishEvent(new PlayerDetached(playerId));
        }
        return find(groupId, account);
    }

    /** Of somebody who has played, only an empty profile without a name stays, for those matches. */
    private void deleteForGood(Player player, UUID deletedBy) {
        if (hasHistory(player)) {
            player.removeData(deletedBy, Instant.now(clock));
        } else {
            players.delete(player);
        }
    }

    private boolean hasHistory(Player player) {
        return histories.stream().anyMatch(history -> history.existsFor(player.getId()));
    }

    /** Checked under the lock: a handover at the same moment is not missed. */
    private Group ownedLocked(UUID groupId, CurrentAccount account) {
        Group group = groups.findLocked(groupId)
                .orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
        access.requireOwner(groupId, account);
        return group;
    }

    private void requireBorn(PlayerDetails details) {
        if (details.birthYear() != null && details.birthYear() > Year.now(clock.withZone(PlatformTime.ZONE)).getValue()) {
            throw new DomainException(CommonErrorCode.INVALID_INPUT);
        }
    }

    private void requirePlace(UUID groupId) {
        if (players.countInGroup(groupId) >= MAX_PLAYERS) {
            throw new DomainException(GroupErrorCode.GROUP_FULL, Map.of("max", MAX_PLAYERS));
        }
    }

    /**
     * The player on the list, if the account runs their group and it is open; a stranger gets the same answer as for one who does
     * not exist. Locked, so that somebody joining with an invitation at the same moment is not missed.
     */
    private Player managedBy(CurrentAccount account, UUID playerId) {
        return requireManaged(players.findLocked(playerId), account);
    }

    private Player ownedBy(CurrentAccount account, UUID playerId) {
        Player player = managedBy(account, playerId);
        access.requireOwner(player.getGroup().getId(), account);
        return player;
    }

    private Player formerManagedBy(CurrentAccount account, UUID playerId) {
        return requireManaged(players.findFormerLocked(playerId), account);
    }

    private Player requireManaged(Optional<Player> found, CurrentAccount account) {
        Player player = found.orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
        access.requireChange(player.getGroup().getId(), account);
        return player;
    }
}
