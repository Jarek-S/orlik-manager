package pl.net.orlik.match;

/** Where an entry is: on the list, on the waiting list (in sign-up order), or withdrawn (kept as history). */
public enum SignupStatus {
    CONFIRMED,
    WAITLIST,
    WITHDRAWN
}
