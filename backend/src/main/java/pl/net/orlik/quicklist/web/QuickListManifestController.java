package pl.net.orlik.quicklist.web;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.match.MatchView;
import pl.net.orlik.quicklist.internal.QuickLists;

/**
 * The web app manifest of one quick list, which its page links instead of the site's: added to a phone's home screen,
 * the icon opens this list, not the home page, and is named after the place. Each list is an app of its own (its
 * own {@code id}), so two lists are two icons. Like the page, it shows no names.
 */
@RestController
class QuickListManifestController {

    static final String MEDIA_TYPE = "application/manifest+json";

    private final QuickLists quickLists;

    QuickListManifestController(QuickLists quickLists) {
        this.quickLists = quickLists;
    }

    @GetMapping(path = "/m/{token}/manifest.webmanifest", produces = MEDIA_TYPE)
    ResponseEntity<Map<String, Object>> manifest(@PathVariable String token) {
        MatchView match;
        try {
            match = quickLists.findPublic(token).match();
        } catch (DomainException e) {
            // Unknown or expired: nothing to install (an icon added before still opens the page, which says so)
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        String list = "/m/" + token;
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("id", list);
        manifest.put("name", match.venue() + " — Orlik");
        manifest.put("short_name", match.venue());
        manifest.put("start_url", list);
        // The whole site: links to the privacy policy or the home page stay in the app's window
        manifest.put("scope", "/");
        manifest.put("display", "standalone");
        manifest.put("background_color", "#061430");
        manifest.put("theme_color", "#0B2663");
        manifest.put("icons", List.of(
                icon("/icons/icon-192.png", "192x192", "any"),
                icon("/icons/icon-512.png", "512x512", "any"),
                icon("/icons/icon-maskable-192.png", "192x192", "maskable"),
                icon("/icons/icon-maskable-512.png", "512x512", "maskable")));
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic()).body(manifest);
    }

    private static Map<String, String> icon(String src, String sizes, String purpose) {
        return Map.of("src", src, "sizes", sizes, "type", "image/png", "purpose", purpose);
    }
}
