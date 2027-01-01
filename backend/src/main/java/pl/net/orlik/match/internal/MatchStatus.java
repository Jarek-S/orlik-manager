package pl.net.orlik.match.internal;

enum MatchStatus {
    SCHEDULED,
    PLAYED,
    /** Only a match of a group: called off, nothing in it changes any more. */
    CANCELLED
}
