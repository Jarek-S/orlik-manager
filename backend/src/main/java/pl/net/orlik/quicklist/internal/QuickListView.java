package pl.net.orlik.quicklist.internal;

import pl.net.orlik.match.MatchView;

/**
 * A quick list as the asking browser sees it.
 *
 * @param organizer the browser manages the list (it gets the panel)
 * @param match     the current date with its entries
 */
public record QuickListView(String token, boolean repeatsWeekly, boolean organizer, MatchView match) {

    /** The browser picks the teams of the current date for the person the organizer chose. */
    public boolean selector() {
        return match.viewerSelects();
    }
}
