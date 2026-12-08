package pl.net.orlik.quicklist.web;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.util.HtmlUtils;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.match.MatchView;
import pl.net.orlik.quicklist.QuickListErrorCode;
import pl.net.orlik.quicklist.internal.QuickListView;
import pl.net.orlik.quicklist.internal.QuickLists;

/**
 * The link preview of a quick list for messenger bots (WhatsApp, Facebook, Telegram, …), which read only the HTML
 * and run no JavaScript: a small page with Open Graph tags — place, date and free places, never names. Caddy sends
 * only those bots here (by User-Agent); people get the frontend at the same address.
 */
@Controller
class QuickListPreviewController {

    private static final List<Locale> LANGUAGES = List.of(Locale.of("pl"), Locale.ENGLISH, Locale.GERMAN);
    private static final String IMAGE = "/images/og-image.jpg";

    private final QuickLists quickLists;
    private final MessageSource messages;
    private final Clock clock;
    private final String publicUrl;

    QuickListPreviewController(QuickLists quickLists, MessageSource messages, Clock clock,
            @Value("${orlik.public-url}") String publicUrl) {
        this.quickLists = quickLists;
        this.messages = messages;
        this.clock = clock;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
    }

    @GetMapping(path = "/m/{token}", produces = MediaType.TEXT_HTML_VALUE)
    ResponseEntity<String> preview(@PathVariable String token,
            @RequestHeader(name = "Accept-Language", required = false) String acceptLanguage) {
        Locale locale = language(acceptLanguage);
        String url = publicUrl + "/m/" + token;
        try {
            QuickListView list = quickLists.findPublic(token);
            return page(HttpStatus.OK, locale, url, title(list.match(), locale), description(list.match(), locale));
        } catch (DomainException e) {
            if (e.code() == QuickListErrorCode.QUICK_LIST_EXPIRED) {
                return page(HttpStatus.OK, locale, url, text("preview.expired.title", locale),
                        text("preview.expired.description", locale));
            }
            if (e.code() == CommonErrorCode.NOT_FOUND) {
                return page(HttpStatus.NOT_FOUND, locale, url, text("preview.notFound.title", locale),
                        text("preview.notFound.description", locale));
            }
            throw e;
        }
    }

    /**
     * "Orlik Słoneczna — sobota, 6 grudnia, 20:00 · 14 miejsc" (Polish time, in the bot's language). The places are in
     * the title, as Facebook often shows no description.
     */
    private String title(MatchView match, Locale locale) {
        ZonedDateTime startsAt = match.startsAt().atZone(PlatformTime.ZONE);
        return match.venue() + " — " + DateTimeFormatter.ofPattern(text("preview.when", locale), locale)
                .format(startsAt) + " · " + places(match.signupLimit(), locale);
    }

    /**
     * "1 miejsce", "24 miejsca", "14 miejsc": the Polish forms; English and German have the same text for "few" and
     * "many".
     */
    private String places(int count, Locale locale) {
        int lastTwo = count % 100;
        int last = count % 10;
        String form = count == 1 ? "one" : last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14) ? "few" : "many";
        return text("preview.places." + form, locale, count);
    }

    private String description(MatchView match, Locale locale) {
        if (!Instant.now(clock).isBefore(match.startsAt())) {
            return text("preview.started", locale);
        }
        if (match.signupsClosed()) {
            return text("preview.closed", locale);
        }
        // Not the free places: a messenger keeps a preview (WhatsApp for good), so a number would soon be wrong
        return text("preview.open", locale);
    }

    /**
     * Only the tags previews read, and a link for a person who gets here anyway. Everything from the list is
     * escaped (the place is typed by the organizer).
     */
    private ResponseEntity<String> page(HttpStatus status, Locale locale, String url, String title,
            String description) {
        String html = """
                <!doctype html>
                <html lang="%1$s">
                <head>
                <meta charset="utf-8">
                <title>%2$s</title>
                <meta name="description" content="%3$s">
                <meta name="robots" content="noindex">
                <meta property="og:type" content="website">
                <meta property="og:site_name" content="Orlik Manager">
                <meta property="og:locale" content="%4$s">
                <meta property="og:url" content="%5$s">
                <meta property="og:title" content="%2$s">
                <meta property="og:description" content="%3$s">
                <meta property="og:image" content="%6$s">
                <meta property="og:image:width" content="1200">
                <meta property="og:image:height" content="630">
                <meta name="twitter:card" content="summary_large_image">
                </head>
                <body>
                <h1>%2$s</h1>
                <p>%3$s</p>
                <p><a href="%5$s">%7$s</a></p>
                </body>
                </html>
                """.formatted(locale.getLanguage(), escape(title), escape(description), ogLocale(locale),
                escape(url), escape(publicUrl + IMAGE), escape(text("preview.open.link", locale)));
        // Short: previews show the current number of free places, and messengers keep their own copy anyway
        return ResponseEntity.status(status)
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic())
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .body(html);
    }

    /** The bot's language when it says one we have, otherwise Polish (most bots send none). */
    static Locale language(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return LANGUAGES.getFirst();
        }
        try {
            Locale found = Locale.lookup(Locale.LanguageRange.parse(acceptLanguage), LANGUAGES);
            return found != null ? found : LANGUAGES.getFirst();
        } catch (IllegalArgumentException e) {
            return LANGUAGES.getFirst();
        }
    }

    private static String ogLocale(Locale locale) {
        return switch (locale.getLanguage()) {
            case "en" -> "en_GB";
            case "de" -> "de_DE";
            default -> "pl_PL";
        };
    }

    private String text(String key, Locale locale, Object... arguments) {
        return messages.getMessage(key, arguments, locale);
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
