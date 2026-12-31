package pl.net.orlik.match.internal;

/** How sign-ups work. */
enum MatchMode {
    /** First come, first served; no approval, no priority for members. */
    QUICK_LIST,
    /** A match of a group, among its own players. */
    GROUP
}
