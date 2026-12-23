package pl.net.orlik.group;

/** What a person may do in a group; kept in the platform's database, never in Keycloak. */
public enum GroupRole {
    /** Created the group or took it over; exactly one in a group. */
    OWNER,
    ADMIN,
    PLAYER;

    boolean managesGroup() {
        return this == OWNER || this == ADMIN;
    }
}
