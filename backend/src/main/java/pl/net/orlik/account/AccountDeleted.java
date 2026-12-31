package pl.net.orlik.account;

import java.util.UUID;

/**
 * Somebody deletes their account. Published within the deleting transaction, with the account's row locked: other
 * modules let go of the account at once, or refuse by throwing a {@code DomainException}, and then nothing changes.
 *
 * @param removeNames the person also wants their name gone from the groups
 */
public record AccountDeleted(UUID accountId, boolean removeNames) {
}
