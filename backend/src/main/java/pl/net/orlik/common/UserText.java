package pl.net.orlik.common;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * What people may type into the platform: an allow-list per kind of text, the same as the frontend's
 * ({@code shared/user-text/user-text.ts}), which keeps other characters out of the fields. Anything else in a request
 * did not come from our page, so the request is refused ({@link AllowedText}), not cleaned.
 *
 * <p>Letters of any alphabet, each with at most two combining marks (accents written apart); no emoji, no invisible
 * or control characters, no non-breaking spaces (the page turns those into plain spaces).
 */
public final class UserText {

    /** Punctuation and symbols of a place and a note. */
    private static final String PUNCTUATION = ".,:;!?()\"„”'’/&#@%*+=€$£°–—-";

    public enum Kind {
        /** A person's or a team's name: letters, digits, spaces and {@code . ' ’ -}; at least one letter. */
        NAME(Pattern.compile("(?:\\p{L}[\\p{Mn}\\p{Mc}]{0,2}|[0-9 .'’-])*"), true),
        /**
         * One line of text (a place): letters, digits, spaces and {@code . , : ; ! ? ( ) " „ ” ' ’ / & # @ % * + = € $ £
         * ° – — -}; at least one letter.
         */
        LINE(Pattern.compile("(?:\\p{L}[\\p{Mn}\\p{Mc}]{0,2}|[0-9 " + PUNCTUATION + "])*"), true),
        /** Text on several lines (a note): like {@link #LINE}, with line breaks, at most one empty line in a row. */
        LINES(Pattern.compile("(?:\\p{L}[\\p{Mn}\\p{Mc}]{0,2}|[0-9 \\n" + PUNCTUATION + "])*"), false);

        private final Pattern allowed;
        private final boolean needsLetter;

        Kind(Pattern allowed, boolean needsLetter) {
            this.allowed = allowed;
            this.needsLetter = needsLetter;
        }
    }

    private static final Pattern LETTER = Pattern.compile("\\p{L}");
    /** Two empty lines in a row (spaces in them aside): one sets parts of a note apart, more only stretch it. */
    private static final Pattern EMPTY_LINES = Pattern.compile("\\n *\\n *\\n");
    private static final Pattern SPACES = Pattern.compile(" {2,}");
    private static final Pattern SPACES_AT_LINE_ENDS = Pattern.compile(" *\\n *");

    private UserText() {
    }

    /**
     * Only allowed characters. Empty text (nothing or plain spaces) is allowed here: whether a field may be empty is
     * up to the field, an optional one takes it for no value.
     */
    public static boolean allowed(Kind kind, String text) {
        if (text.chars().allMatch(c -> c == ' ')) {
            return true;
        }
        return kind.allowed.matcher(text).matches() && (!kind.needsLetter || LETTER.matcher(text).find())
                && !EMPTY_LINES.matcher(text).find();
    }

    /**
     * The form kept and compared: accents joined to their letters (NFC, so "é" typed two ways is one "é"), single
     * spaces, nothing around.
     */
    public static String clean(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFC);
        String single = SPACES.matcher(normalized).replaceAll(" ");
        return SPACES_AT_LINE_ENDS.matcher(single).replaceAll("\n").strip();
    }
}
