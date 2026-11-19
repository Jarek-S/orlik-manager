package pl.net.orlik.account;

import java.util.UUID;

/**
 * The signed-in user's account, resolved from the access token on every request — the principal of the request's
 * {@code Authentication} (use {@code @AuthenticationPrincipal CurrentAccount}).
 *
 * @param operator platform operator; read from the database on every request, so a change applies immediately
 */
public record CurrentAccount(UUID id, String email, boolean emailVerified, boolean operator) {
}
