package pl.net.orlik.account;

/** Accounts for other modules. */
public interface Accounts {

    /**
     * To be called, within the caller's transaction, before tying anything new to the account (a group, a profile):
     * the request may have been authenticated just before the account was deleted. {@code ACCOUNT_DELETED} if so;
     * otherwise a deletion waits until the transaction ends, and then sees what it has added.
     */
    void requireActive(CurrentAccount account);
}
