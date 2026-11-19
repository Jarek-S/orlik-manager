package pl.net.orlik.account.internal;

/** Platform-wide role of an account (not from Keycloak). */
enum PlatformRole {
    /** Service tasks across all groups; the first ones come from {@code orlik.operators}, later ones are granted. */
    OPERATOR
}
