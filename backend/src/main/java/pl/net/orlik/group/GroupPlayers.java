package pl.net.orlik.group;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.Accounts;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.group.internal.Player;
import pl.net.orlik.group.internal.PlayerRepository;

/**
 * Players' profiles for other modules, within their transaction. The {@code lock…} methods hold the player's row
 * until it ends, so changes around one player (inviting, taking back, joining) happen one after another.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class GroupPlayers {

    private final PlayerRepository players;
    private final GroupAccess access;
    private final Accounts accounts;
    private final Clock clock;

    GroupPlayers(PlayerRepository players, GroupAccess access, Accounts accounts, Clock clock) {
        this.players = players;
        this.access = access;
        this.accounts = accounts;
        this.clock = clock;
    }

    /** Nothing to lock, and no error, when the player is no longer on the list: the caller checks its own data next. */
    public void lock(UUID playerId) {
        players.findLocked(playerId);
    }

    /** Locks a player of an open group the account runs (see {@link GroupAccess#requireChange}). */
    public void lockManaged(UUID playerId, CurrentAccount account) {
        access.requireChange(findLocked(playerId).getGroup().getId(), account);
    }

    /** As {@link #lockManaged}; {@code PLAYER_HAS_ACCOUNT} if the profile is already somebody's. */
    public void lockWithoutAccount(UUID playerId, CurrentAccount account) {
        lockManaged(playerId, account);
        if (findLocked(playerId).hasAccount()) {
            throw new DomainException(GroupErrorCode.PLAYER_HAS_ACCOUNT);
        }
    }

    /** As {@link #lockManaged}; {@code PLAYER_WITHOUT_ACCOUNT} if nobody signs in as the player. */
    public void lockWithAccount(UUID playerId, CurrentAccount account) {
        lockManaged(playerId, account);
        if (!findLocked(playerId).hasAccount()) {
            throw new DomainException(GroupErrorCode.PLAYER_WITHOUT_ACCOUNT);
        }
    }

    /** Ids of the players without an account, for those who run the group. */
    @Transactional(readOnly = true, propagation = Propagation.MANDATORY)
    public List<UUID> withoutAccount(UUID groupId, CurrentAccount account) {
        access.requireManage(groupId, account);
        return players.findIdsWithoutAccount(groupId);
    }

    /** No access check: for a caller who knows a secret leading to the player. */
    @Transactional(readOnly = true, propagation = Propagation.MANDATORY)
    public PlayerProfile profile(UUID playerId) {
        Player player = players.findById(playerId)
                .orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
        return new PlayerProfile(player.getGroup().getId(), player.getGroup().getName(), player.getDisplayName());
    }

    @Transactional(readOnly = true, propagation = Propagation.MANDATORY)
    public boolean isMember(UUID groupId, UUID accountId) {
        return players.findRole(groupId, accountId).isPresent();
    }

    /**
     * Makes the profile the account's own, with its history; {@code ALREADY_IN_GROUP} if the account has another one
     * in the group, {@code GROUP_CLOSED} if the group is closed. No access check: the caller holds an invitation.
     *
     * @return the group joined
     */
    public UUID claim(UUID playerId, String displayName, CurrentAccount account) {
        Player player = findLocked(playerId);
        UUID groupId = player.getGroup().getId();
        access.requireOpen(groupId);
        accounts.requireActive(account);
        if (isMember(groupId, account.id())) {
            throw new DomainException(GroupErrorCode.ALREADY_IN_GROUP);
        }
        if (player.hasAccount()) {
            throw new DomainException(GroupErrorCode.PLAYER_HAS_ACCOUNT);
        }
        player.claim(account.id(), displayName, Instant.now(clock));
        return groupId;
    }

    private Player findLocked(UUID playerId) {
        return players.findLocked(playerId)
                .orElseThrow(() -> new DomainException(CommonErrorCode.NOT_FOUND));
    }

    /**
     * The account's own player in the group, locked, and the group open ({@code GROUP_CLOSED}). Somebody who only
     * looks at the group (an operator) gets {@code ACCESS_DENIED}, a stranger {@code NOT_FOUND}.
     */
    public UUID lockOwn(UUID groupId, CurrentAccount account) {
        Optional<Player> own = players.findOwnLocked(groupId, account.id());
        if (own.isEmpty()) {
            access.requireView(groupId, account);
            throw new DomainException(CommonErrorCode.ACCESS_DENIED);
        }
        access.requireOpen(groupId);
        return own.get().getId();
    }

    /** The account's own player in the group. */
    @Transactional(readOnly = true, propagation = Propagation.MANDATORY)
    public Optional<UUID> own(UUID groupId, UUID accountId) {
        return players.findOwnId(groupId, accountId);
    }

    /** The account's own players in all its groups but the closed ones, where nothing changes. */
    @Transactional(readOnly = true, propagation = Propagation.MANDATORY)
    public List<Membership> ownInOpenGroups(UUID accountId) {
        return players.findWithGroups(accountId).stream().filter(player -> !player.getGroup().isClosed())
                .map(player -> new Membership(player.getGroup().getId(), player.getGroup().getName(), player.getId(),
                        player.getRole().managesGroup()))
                .toList();
    }

    /** Names by player id, also of those who left; without an entry for somebody whose name has been removed. */
    @Transactional(readOnly = true, propagation = Propagation.MANDATORY)
    public Map<UUID, String> names(Collection<UUID> playerIds) {
        return players.findAllById(playerIds).stream().filter(player -> player.getDisplayName() != null)
                .collect(Collectors.toMap(Player::getId, Player::getDisplayName));
    }
}
