package pl.net.orlik.invitation.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.SecureTokens;
import pl.net.orlik.group.GroupClosed;
import pl.net.orlik.group.GroupPlayers;
import pl.net.orlik.group.PlayerProfile;
import pl.net.orlik.group.PlayersLeave;
import pl.net.orlik.invitation.InvitationErrorCode;

/** Creating, taking back and using invitation links. */
@Service
@Transactional
public class Invitations {

    private static final int TOKEN_BYTES = 32;

    private final InvitationRepository invitations;
    private final GroupPlayers players;
    private final Clock clock;

    Invitations(InvitationRepository invitations, GroupPlayers players, Clock clock) {
        this.invitations = invitations;
        this.players = players;
        this.clock = clock;
    }

    public record Pending(UUID playerId, Instant expiresAt) {
    }

    /** @param token the secret of the link; the database keeps only its hash */
    public record Created(String token, Pending invitation) {
    }

    /**
     * @param playerName {@code null} without signing in: the link may have got into the wrong hands
     * @param myGroupId  the group, if the signed-in user belongs to it
     */
    public record Preview(String groupName, String playerName, UUID myGroupId) {
    }

    public Created invite(UUID playerId, CurrentAccount account) {
        players.lockWithoutAccount(playerId, account);
        invitations.revokePending(playerId);
        String token = SecureTokens.base64Url(TOKEN_BYTES);
        Invitation invitation = invitations.save(
                new Invitation(playerId, SecureTokens.sha256(token), account.id(), Instant.now(clock)));
        return new Created(token, pending(invitation));
    }

    public void revoke(UUID playerId, CurrentAccount account) {
        players.lockManaged(playerId, account);
        invitations.revokePending(playerId);
    }

    /** Nobody joins a closed group. In the closing transaction, not after it: either both happen or neither. */
    @EventListener
    void on(GroupClosed closed) {
        invitations.revokeAllPending(closed.playersWithoutAccount());
    }

    /** The old link does not let anybody in, also when the player is restored later. */
    @EventListener
    void on(PlayersLeave leave) {
        invitations.revokeAllPending(leave.playerIds());
    }

    @Transactional(readOnly = true)
    public List<Pending> pending(UUID groupId, CurrentAccount account) {
        return invitations.findPending(players.withoutAccount(groupId, account)).stream()
                .map(Invitations::pending).toList();
    }

    /** @param account {@code null} for a visitor who has not signed in */
    @Transactional(readOnly = true)
    public Preview preview(String token, CurrentAccount account) {
        Invitation invitation = invitations.findByTokenHash(SecureTokens.sha256(token)).orElseThrow(Invitations::invalid);
        boolean usable = invitation.usable(Instant.now(clock));
        if (!usable && (account == null || !invitation.acceptedBy(account.id()))) {
            throw invalid();
        }
        PlayerProfile player = players.profile(invitation.getPlayerId());
        if (account == null) {
            return new Preview(player.groupName(), null, null);
        }
        boolean member = players.isMember(player.groupId(), account.id());
        if (!usable && !member) {
            // Used the link once, but has been detached from the profile since
            throw invalid();
        }
        return new Preview(player.groupName(), player.displayName(), member ? player.groupId() : null);
    }

    /** @return the group joined */
    public UUID accept(String token, String displayName, CurrentAccount account) {
        String tokenHash = SecureTokens.sha256(token);
        UUID playerId = invitations.findPlayerId(tokenHash).orElseThrow(Invitations::invalid);
        players.lock(playerId);
        // Read after locking: of two people using the link at once, the second finds it used
        Instant now = Instant.now(clock);
        Invitation invitation = invitations.findByTokenHash(tokenHash)
                .filter(found -> found.usable(now)).orElseThrow(Invitations::invalid);
        UUID groupId = players.claim(playerId, displayName, account);
        invitation.accept(account.id(), now);
        return groupId;
    }

    private static Pending pending(Invitation invitation) {
        return new Pending(invitation.getPlayerId(), invitation.getExpiresAt());
    }

    private static DomainException invalid() {
        return new DomainException(InvitationErrorCode.INVITATION_INVALID);
    }
}
