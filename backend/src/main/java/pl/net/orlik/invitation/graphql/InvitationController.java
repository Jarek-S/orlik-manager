package pl.net.orlik.invitation.graphql;

import static pl.net.orlik.common.UserText.Kind.NAME;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.AllowedText;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.invitation.internal.Invitations;

/** {@code invitation.graphqls}. */
@Controller
class InvitationController {

    private final Invitations invitations;

    InvitationController(Invitations invitations) {
        this.invitations = invitations;
    }

    record PlayerInvitation(UUID playerId, OffsetDateTime expiresAt) {

        static PlayerInvitation of(Invitations.Pending pending) {
            return new PlayerInvitation(pending.playerId(),
                    pending.expiresAt().atZone(PlatformTime.ZONE).toOffsetDateTime());
        }
    }

    record CreatedInvitation(String token, PlayerInvitation invitation) {
    }

    /** Also without signing in: {@code account} is then {@code null}. */
    @QueryMapping
    Invitations.Preview invitation(@Argument String token, @AuthenticationPrincipal CurrentAccount account) {
        return invitations.preview(token, account);
    }

    @QueryMapping
    List<PlayerInvitation> groupInvitations(@Argument UUID groupId, @AuthenticationPrincipal CurrentAccount account) {
        return invitations.pending(groupId, account).stream().map(PlayerInvitation::of).toList();
    }

    @MutationMapping
    CreatedInvitation invitePlayer(@Argument UUID playerId, @AuthenticationPrincipal CurrentAccount account) {
        Invitations.Created created = invitations.invite(playerId, account);
        return new CreatedInvitation(created.token(), PlayerInvitation.of(created.invitation()));
    }

    @MutationMapping
    boolean revokeInvitation(@Argument UUID playerId, @AuthenticationPrincipal CurrentAccount account) {
        invitations.revoke(playerId, account);
        return true;
    }

    @MutationMapping
    UUID acceptInvitation(@Argument String token,
                          @Argument @NotBlank @Size(max = 40) @AllowedText(NAME) String displayName,
                          @AuthenticationPrincipal CurrentAccount account) {
        return invitations.accept(token, displayName, account);
    }
}
