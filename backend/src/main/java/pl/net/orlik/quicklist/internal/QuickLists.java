package pl.net.orlik.quicklist.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.net.orlik.common.BrowserId;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.SecureTokens;
import pl.net.orlik.common.graphql.Visitor;
import pl.net.orlik.common.protection.HumanCheck;
import pl.net.orlik.common.protection.RateLimiter;
import pl.net.orlik.match.MatchDetails;
import pl.net.orlik.match.MatchSignups;
import pl.net.orlik.match.MatchView;
import pl.net.orlik.match.TeamSide;
import pl.net.orlik.quicklist.QuickListErrorCode;

/**
 * What a visitor can do with a quick list. Who may do it comes from tokens, not accounts: the public link (anyone
 * who has it), the browser's cookie (its own entries, the lists it manages) and the organizer link. The organizer
 * may hand picking the teams to a person on the list (the selector: their browser, or the one that opens the selector
 * link). Players see the teams only once they are published.
 */
@Service
@Transactional
@EnableConfigurationProperties(QuickListProperties.class)
public class QuickLists {

    /** About 71 bits: cannot be guessed, short enough to type. */
    static final int PUBLIC_TOKEN_LENGTH = 12;
    /** 256 bits (the specification asks for at least 128). */
    static final int ORGANIZER_TOKEN_BYTES = 32;
    private static final String PUBLIC_TOKEN_PATTERN = "[0-9A-Za-z]{" + PUBLIC_TOKEN_LENGTH + "}";

    private final QuickListRepository lists;
    private final ExpiredQuickLists expired;
    private final MatchSignups matches;
    private final HumanCheck humanCheck;
    private final RateLimiter rateLimiter;
    private final QuickListProperties properties;
    private final Clock clock;

    QuickLists(QuickListRepository lists, ExpiredQuickLists expired, MatchSignups matches, HumanCheck humanCheck,
            RateLimiter rateLimiter, QuickListProperties properties, Clock clock) {
        this.lists = lists;
        this.expired = expired;
        this.matches = matches;
        this.humanCheck = humanCheck;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.clock = clock;
    }

    /** @param organizerToken shown once, in the organizer link; only its hash is stored */
    public record Created(QuickListView list, String organizerToken) {
    }

    /**
     * A new list: its first date, both links, and this browser as its organizer.
     *
     * @param organizerName when the organizer plays too: their entry, first on the list and withdrawable from this
     *                      browser like any other; blank or {@code null} = no entry
     */
    public Created create(MatchDetails details, boolean repeatsWeekly, String organizerName, String humanCheckToken,
            Visitor visitor) {
        rateLimiter.acquire("quick-list.create", visitor.address(), properties.createLimit());
        humanCheck.verify(humanCheckToken, visitor.address());
        UUID matchId = matches.createQuickListMatch(details);
        BrowserId browser = visitor.identifyBrowser();
        String organizerToken = SecureTokens.base64Url(ORGANIZER_TOKEN_BYTES);
        QuickList list = lists.save(new QuickList(newPublicToken(), SecureTokens.sha256(organizerToken),
                repeatsWeekly, matchId, browser, Instant.now(clock)));
        if (organizerName != null && !organizerName.isBlank()) {
            matches.signUp(matchId, organizerName, browser);
        }
        return new Created(view(list, Optional.of(browser)), organizerToken);
    }

    @Transactional(readOnly = true)
    public QuickListView find(String token, Visitor visitor) {
        return view(byPublicToken(token), visitor.browser());
    }

    /** For a link preview (no visitor, no cookie): what anyone with the link sees, without "mine" or "organizer". */
    @Transactional(readOnly = true)
    public QuickListView findPublic(String token) {
        return view(byPublicToken(token), Optional.empty());
    }

    public QuickListView signUp(String token, String name, String humanCheckToken, Visitor visitor) {
        QuickList list = byPublicToken(token);
        rateLimiter.acquire("quick-list.sign-up", visitor.address(), properties.signUpLimit());
        humanCheck.verify(humanCheckToken, visitor.address());
        BrowserId browser = visitor.identifyBrowser();
        return seenBy(list, Optional.of(browser), matches.signUp(list.currentMatchId(), name, browser));
    }

    /** Only the browser that added the entry; without a cookie there is nothing to withdraw. */
    public QuickListView withdraw(String token, UUID signupId, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId browser = visitor.browser()
                .orElseThrow(() -> new DomainException(CommonErrorCode.ACCESS_DENIED));
        visitor.identifyBrowser();
        return seenBy(list, Optional.of(browser), matches.withdraw(list.currentMatchId(), signupId, browser));
    }

    /** The organizer link opened: this browser manages the list from now on (the link is not needed again). */
    public QuickListView claim(String organizerToken, Visitor visitor) {
        QuickList list = lists.findByOrganizerTokenHash(SecureTokens.sha256(organizerToken))
                .orElseThrow(() -> new DomainException(QuickListErrorCode.ORGANIZER_LINK_INVALID));
        BrowserId browser = visitor.identifyBrowser();
        list.addOrganizerDevice(browser, Instant.now(clock));
        return view(list, Optional.of(browser));
    }

    /** The organizer adds someone who has no phone at hand: no anti-bot check, no per-browser limit. */
    public QuickListView addByOrganizer(String token, String name, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId organizer = requireOrganizer(list, visitor);
        rateLimiter.acquire("quick-list.organizer-add", visitor.address(), properties.signUpLimit());
        return view(list, organizer, matches.addByOrganizer(list.currentMatchId(), name, Optional.of(organizer)));
    }

    public QuickListView removeByOrganizer(String token, UUID signupId, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId organizer = requireOrganizer(list, visitor);
        return view(list, organizer,
                matches.removeByOrganizer(list.currentMatchId(), signupId, Optional.of(organizer)));
    }

    /** New details of the current date and whether the list repeats weekly. */
    public QuickListView update(String token, MatchDetails details, boolean repeatsWeekly, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId organizer = requireOrganizer(list, visitor);
        MatchView match = matches.changeDetails(list.currentMatchId(), details, Optional.of(organizer));
        list.changeRepeating(repeatsWeekly, Instant.now(clock));
        return view(list, organizer, match);
    }

    public QuickListView closeSignups(String token, boolean closed, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId organizer = requireOrganizer(list, visitor);
        return view(list, organizer, matches.closeSignups(list.currentMatchId(), closed, Optional.of(organizer)));
    }

    // The teams: the organizer, or the person the organizer chose to pick them (the selector)

    /** A person from the list into a team; {@code null}: out of the teams. */
    public QuickListView assignToTeam(String token, UUID signupId, TeamSide side, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId picker = requireTeamPicker(list, visitor);
        return view(list, picker, matches.assignToTeam(list.currentMatchId(), signupId, side, Optional.of(picker)));
    }

    public QuickListView drawTeams(String token, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId picker = requireTeamPicker(list, visitor);
        return view(list, picker, matches.drawTeams(list.currentMatchId(), Optional.of(picker)));
    }

    public QuickListView clearTeams(String token, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId picker = requireTeamPicker(list, visitor);
        return view(list, picker, matches.clearTeams(list.currentMatchId(), Optional.of(picker)));
    }

    public QuickListView renameTeam(String token, TeamSide side, String name, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId picker = requireTeamPicker(list, visitor);
        return view(list, picker, matches.renameTeam(list.currentMatchId(), side, name, Optional.of(picker)));
    }

    public QuickListView publishLineups(String token, boolean published, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId picker = requireTeamPicker(list, visitor);
        return view(list, picker, matches.publishLineups(list.currentMatchId(), published, Optional.of(picker)));
    }

    /** The organizer chooses who picks the teams of the current date; {@code null}: nobody, the organizer. */
    public QuickListView chooseSelector(String token, UUID signupId, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId organizer = requireOrganizer(list, visitor);
        return view(list, organizer, matches.chooseSelector(list.currentMatchId(), signupId, Optional.of(organizer)));
    }

    /** @return the token of the new selector link — shown once; the old link stops working */
    public String renewSelectorLink(String token, Visitor visitor) {
        QuickList list = byPublicToken(token);
        requireOrganizer(list, visitor);
        String selectorToken = SecureTokens.base64Url(ORGANIZER_TOKEN_BYTES);
        matches.replaceSelectorLink(list.currentMatchId(), SecureTokens.sha256(selectorToken));
        return selectorToken;
    }

    /** The selector link opened: this browser picks the teams of the list's current date (not of an earlier one). */
    public QuickListView claimSelector(String selectorToken, Visitor visitor) {
        BrowserId browser = visitor.identifyBrowser();
        UUID matchId = matches.claimSelector(SecureTokens.sha256(selectorToken), browser)
                .orElseThrow(() -> new DomainException(QuickListErrorCode.SELECTOR_LINK_INVALID));
        QuickList list = lists.findByMatchId(matchId)
                .filter(found -> found.currentMatchId().equals(matchId))
                .orElseThrow(() -> new DomainException(QuickListErrorCode.SELECTOR_LINK_INVALID));
        return view(list, Optional.of(browser));
    }

    /** @return the token of the new organizer link — shown once, like when the list was created */
    public String renewOrganizerLink(String token, Visitor visitor) {
        QuickList list = byPublicToken(token);
        BrowserId organizer = requireOrganizer(list, visitor);
        String organizerToken = SecureTokens.base64Url(ORGANIZER_TOKEN_BYTES);
        list.replaceOrganizerToken(SecureTokens.sha256(organizerToken), organizer, Instant.now(clock));
        return organizerToken;
    }

    /** The browser manages the list (cookie); otherwise {@code ACCESS_DENIED}. Using it extends the cookie. */
    private static BrowserId requireOrganizer(QuickList list, Visitor visitor) {
        BrowserId browser = visitor.browser().filter(id -> list.managedBy(Optional.of(id)))
                .orElseThrow(() -> new DomainException(CommonErrorCode.ACCESS_DENIED));
        visitor.identifyBrowser();
        return browser;
    }

    /** The organizer, or the browser of the person chosen to pick the teams; otherwise {@code ACCESS_DENIED}. */
    private BrowserId requireTeamPicker(QuickList list, Visitor visitor) {
        BrowserId browser = visitor.browser()
                .filter(id -> list.managedBy(Optional.of(id)) || matches.selectedBy(list.currentMatchId(), id))
                .orElseThrow(() -> new DomainException(CommonErrorCode.ACCESS_DENIED));
        visitor.identifyBrowser();
        return browser;
    }

    private static QuickListView view(QuickList list, BrowserId viewer, MatchView match) {
        return seenBy(list, Optional.of(viewer), match);
    }

    /** The organizer and the selector see the teams always, players only once they are published. */
    private static QuickListView seenBy(QuickList list, Optional<BrowserId> browser, MatchView match) {
        boolean organizer = list.managedBy(browser);
        return new QuickListView(list.publicToken(), list.repeatsWeekly(), organizer,
                organizer || match.viewerSelects() || match.lineupsPublished() ? match : match.withoutLineups());
    }

    private QuickList byPublicToken(String token) {
        if (token == null || !token.matches(PUBLIC_TOKEN_PATTERN)) {
            throw new DomainException(CommonErrorCode.NOT_FOUND);
        }
        return lists.findByPublicToken(token).orElseThrow(() -> expired.expiredAt(token)
                .map(at -> new DomainException(QuickListErrorCode.QUICK_LIST_EXPIRED, Map.of("expiredAt",
                        at.toString())))
                .orElseGet(() -> new DomainException(CommonErrorCode.NOT_FOUND)));
    }

    private QuickListView view(QuickList list, Optional<BrowserId> browser) {
        return seenBy(list, browser, matches.view(list.currentMatchId(), browser));
    }

    /** A token not used by a list now nor by an expired one. */
    private String newPublicToken() {
        String token;
        do {
            token = SecureTokens.base62(PUBLIC_TOKEN_LENGTH);
        } while (lists.existsByPublicToken(token) || expired.expiredAt(token).isPresent());
        return token;
    }
}
