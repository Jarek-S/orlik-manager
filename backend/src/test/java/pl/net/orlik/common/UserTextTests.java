package pl.net.orlik.common;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.net.orlik.common.UserText.Kind.LINE;
import static pl.net.orlik.common.UserText.Kind.LINES;
import static pl.net.orlik.common.UserText.Kind.NAME;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The same cases as the frontend's {@code user-text.spec.ts}: both sides must agree. */
class UserTextTests {

    @ParameterizedTest
    @ValueSource(strings = {"Jan", "Jan Kowalski", "Łukasz Ż.", "O'Neill", "D’Artagnan", "Anna-Maria", "Kuba 2",
            "Jürgen Groß", "Řehoř", "Олександр", "Nguyễn", "Cafe\u0301", "", "  "})
    void namesOfAnyAlphabetPass(String name) {
        assertThat(UserText.allowed(NAME, name)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Jan\u00A0Kowalski", "Jan\u200B", "\u200BJan", "Jan\u200DKowalski", "Jan\uFEFF", "Jan\t",
            "Jan\n", "Jan\u0000", "Jan\u202E", "Kuba ⚽", "Kuba 😀", "<b>Jan</b>", "jan@orlik", "Jan, Ola", "a\u0301\u0301\u0301",
            "\u0301Jan", "1\u20E3", "\u00A0", "...", "12", "-"})
    void namesWithOtherCharactersOrNoLetterAreRefused(String name) {
        assertThat(UserText.allowed(NAME, name)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Orlik Słoneczna", "SP nr 12, ul. Szkolna 3/5", "Hala „Arena” (boisko B)", "Orlik #2 & hala",
            "Boisko: 40 na 20? Tak!", "Stadion °C +5"})
    void placesWithPunctuationPass(String place) {
        assertThat(UserText.allowed(LINE, place)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Orlik\nSłoneczna", "Orlik ⚽", "Orlik <script>", "Orlik\u00A0B", "12/5", "Orlik [B]",
            "Orlik ¿", "Orlik_B", "Orlik × 2", "Orlik ~B", "Orlik ‽"})
    void placesWithOtherCharactersOrNoLetterAreRefused(String place) {
        assertThat(UserText.allowed(LINE, place)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Zbiórka 19:50!\nPłatne 15 zł (BLIK) — 600 100 200.", "100% obecności, e-mail: jan@orlik.net.pl",
            "1 = 2", "Zbiórka 19:50\n\nPłatne", "Zbiórka 19:50\n \nPłatne"})
    void notesOnSeveralLinesPass(String note) {
        assertThat(UserText.allowed(LINES, note)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Zbiórka\r\n19:50", "Zbiórka ⚽", "a < b", "Zbiórka\u200B", "\t19:50",
            "Zbiórka\n\n\nPłatne", "Zbiórka\n \n  \nPłatne", "Zbiórka [19:50]", "Zbiórka_19:50"})
    void notesWithOtherCharactersAreRefused(String note) {
        assertThat(UserText.allowed(LINES, note)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {" Jan  Kowalski ", "Jan Kowalski", "  Jan Kowalski"})
    void cleanLeavesSingleSpacesAndNothingAround(String name) {
        assertThat(UserText.clean(name)).isEqualTo("Jan Kowalski");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Cafe\u0301", "Café"})
    void cleanJoinsAccentsToTheirLetters(String name) {
        assertThat(UserText.clean(name)).isEqualTo("Café");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Zbiórka 19:50 \n  Płatne", "Zbiórka  19:50\nPłatne"})
    void cleanKeepsLinesWithoutSpacesAroundThem(String note) {
        assertThat(UserText.clean(note)).isEqualTo("Zbiórka 19:50\nPłatne");
    }
}
