package pl.net.orlik.group;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.group.internal.Group;
import pl.net.orlik.group.internal.GroupRepository;
import pl.net.orlik.group.internal.PlayerRepository;

/** Who may do what in a group — the only place with these rules. */
@Component
public class GroupAccess {

    private final GroupRepository groups;
    private final PlayerRepository players;

    GroupAccess(GroupRepository groups, PlayerRepository players) {
        this.groups = groups;
        this.players = players;
    }

    /**
     * Lets in members and platform operators. Anyone else gets {@code NOT_FOUND}, the same as for a group that does
     * not exist: a stranger does not learn that it does.
     *
     * @return the account's role; empty for an operator who is not a member
     */
    @Transactional(readOnly = true)
    public Optional<GroupRole> requireView(UUID groupId, CurrentAccount account) {
        Optional<GroupRole> role = players.findRole(groupId, account.id());
        if (role.isEmpty() && !(account.operator() && groups.existsById(groupId))) {
            throw new DomainException(CommonErrorCode.NOT_FOUND);
        }
        return role;
    }

    /**
     * Lets in those who run the group: its owner and admins. Other members and a platform operator (who only looks)
     * get {@code ACCESS_DENIED}, a stranger {@code NOT_FOUND}.
     */
    @Transactional(readOnly = true)
    public void requireManage(UUID groupId, CurrentAccount account) {
        if (!manages(groupId, account)) {
            throw new DomainException(CommonErrorCode.ACCESS_DENIED);
        }
    }

    /** As {@link #requireManage}, for changing something in the group; {@code GROUP_CLOSED} if it is closed. */
    @Transactional
    public void requireChange(UUID groupId, CurrentAccount account) {
        requireManage(groupId, account);
        requireOpen(groupId);
    }

    /**
     * Whether somebody with the role {@code viewer} (empty: not a member) sees the birth year, height and weight in a
     * profile: always in their own ({@code own}) and when they run the group, other members only if the person shares
     * them; a platform operator never does.
     */
    public boolean seesDetails(Optional<GroupRole> viewer, boolean own, boolean shared) {
        return own || viewer.isPresent() && (shared || viewer.get().managesGroup());
    }

    /**
     * Lets in whoever may correct a profile in an open group: the person whose it is ({@code own}) and those who run
     * the group; anyone else as in {@link #requireManage}.
     */
    @Transactional
    public void requireProfileChange(UUID groupId, boolean own, CurrentAccount account) {
        if (!own) {
            requireManage(groupId, account);
        }
        requireOpen(groupId);
    }

    /**
     * {@code GROUP_CLOSED} if the group is closed. An open one stays open until the transaction ends: closing waits.
     * Lock the player first, if any (see {@link GroupRepository}).
     */
    @Transactional
    public void requireOpen(UUID groupId) {
        if (groups.findForChangeInside(groupId).filter(Group::isClosed).isPresent()) {
            throw new DomainException(GroupErrorCode.GROUP_CLOSED);
        }
    }

    /** Whether the account runs the group, for what others in it simply do not see; a stranger gets {@code NOT_FOUND}. */
    @Transactional(readOnly = true)
    public boolean manages(UUID groupId, CurrentAccount account) {
        return requireView(groupId, account).map(GroupRole::managesGroup).orElse(false);
    }

    /** Lets in the group's owner, who alone decides about roles; anyone else as in {@link #requireManage}. */
    @Transactional(readOnly = true)
    public void requireOwner(UUID groupId, CurrentAccount account) {
        if (requireView(groupId, account).orElse(null) != GroupRole.OWNER) {
            throw new DomainException(CommonErrorCode.ACCESS_DENIED);
        }
    }

    /**
     * Lets in whoever may take a person with the role {@code target} out of the group: the owner — admins and
     * players, an admin — only players. Nobody takes out the owner, who hands the group over first.
     */
    @Transactional(readOnly = true)
    public void requireTakeOut(UUID groupId, GroupRole target, CurrentAccount account) {
        requireManage(groupId, account);
        GroupRole role = requireView(groupId, account).orElseThrow();
        if (target == GroupRole.OWNER || target == GroupRole.ADMIN && role != GroupRole.OWNER) {
            throw new DomainException(CommonErrorCode.ACCESS_DENIED);
        }
    }
}
