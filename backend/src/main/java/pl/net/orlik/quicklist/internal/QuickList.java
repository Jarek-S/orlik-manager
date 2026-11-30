package pl.net.orlik.quicklist.internal;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import pl.net.orlik.common.BrowserId;

/**
 * A quick list: its two links, its matches (one per date — a weekly list gets a new one after each match) and the
 * browsers of its organizers. The links stay the same for all dates.
 */
@Entity
@Table(name = "quick_list")
public class QuickList {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    /** In the public link {@code /m/<token>}; not secret (players share it), so kept as it is. */
    @Column(name = "public_token", nullable = false, updatable = false)
    private String publicToken;

    /** SHA-256 of the organizer link's token — the token itself is shown once and never stored. */
    @Column(name = "organizer_token_hash", nullable = false)
    private String organizerTokenHash;

    @Column(name = "repeats_weekly", nullable = false)
    private boolean repeatsWeekly;

    @Column(name = "empty_occurrences", nullable = false)
    private int emptyOccurrences;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @ElementCollection
    @CollectionTable(name = "quick_list_match", joinColumns = @JoinColumn(name = "quick_list_id"))
    private List<Occurrence> occurrences = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "quick_list_device", joinColumns = @JoinColumn(name = "quick_list_id"))
    private Set<OrganizerDevice> devices = new HashSet<>();

    protected QuickList() {
    }

    /** @param creator the browser that created the list — its organizer from the start */
    public QuickList(String publicToken, String organizerTokenHash, boolean repeatsWeekly, UUID firstMatchId,
            BrowserId creator, Instant now) {
        this.publicToken = publicToken;
        this.organizerTokenHash = organizerTokenHash;
        this.repeatsWeekly = repeatsWeekly;
        this.occurrences.add(new Occurrence(firstMatchId, 1));
        this.devices.add(new OrganizerDevice(creator.hash(), now));
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** The match of the current (latest) date. */
    public UUID currentMatchId() {
        return occurrences.stream().max(Comparator.comparingInt(Occurrence::sequence)).orElseThrow().matchId();
    }

    /**
     * A weekly list after a match: counts dates in a row nobody signed up for (any sign-up resets it).
     *
     * @return dates in a row without sign-ups, this one included
     */
    public int countPlayedDate(boolean hadSignups, Instant now) {
        emptyOccurrences = hadSignups ? 0 : emptyOccurrences + 1;
        updatedAt = now;
        return emptyOccurrences;
    }

    /** The next date of a weekly list becomes the current one; the links stay the same. */
    public void addDate(UUID matchId, Instant now) {
        int last = occurrences.stream().mapToInt(Occurrence::sequence).max().orElse(0);
        occurrences.add(new Occurrence(matchId, last + 1));
        updatedAt = now;
    }

    /** All its dates (matches), to delete them with the list. */
    public List<UUID> matchIds() {
        return occurrences.stream().map(Occurrence::matchId).toList();
    }

    /** The browser manages this list: it created it or opened the organizer link. */
    public boolean managedBy(Optional<BrowserId> browser) {
        return browser.map(id -> devices.stream().anyMatch(device -> device.browserHash().equals(id.hash())))
                .orElse(false);
    }

    /** The organizer link opened in this browser: from now on it manages the list without the link. */
    public void addOrganizerDevice(BrowserId browser, Instant now) {
        if (!managedBy(Optional.of(browser))) {
            devices.add(new OrganizerDevice(browser.hash(), now));
            updatedAt = now;
        }
    }

    /** Off: the list ends with the current date (and expires like a one-off list); on: it moves on weekly again. */
    public void changeRepeating(boolean repeatsWeekly, Instant now) {
        this.repeatsWeekly = repeatsWeekly;
        updatedAt = now;
    }

    /**
     * A new organizer link: the old one stops working and only the browser asking keeps managing the list — the
     * others have to open the new link (e.g. after the old one reached the wrong people).
     */
    public void replaceOrganizerToken(String organizerTokenHash, BrowserId keeper, Instant now) {
        this.organizerTokenHash = organizerTokenHash;
        devices.removeIf(device -> !device.browserHash().equals(keeper.hash()));
        updatedAt = now;
    }

    public String publicToken() {
        return publicToken;
    }

    public boolean repeatsWeekly() {
        return repeatsWeekly;
    }

    @Embeddable
    record Occurrence(@Column(name = "match_id", nullable = false) UUID matchId,
            @Column(name = "sequence", nullable = false) int sequence) {
    }

    @Embeddable
    record OrganizerDevice(@Column(name = "browser_hash", nullable = false) String browserHash,
            @Column(name = "created_at", nullable = false) Instant createdAt) {
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof QuickList list && id != null && id.equals(list.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
