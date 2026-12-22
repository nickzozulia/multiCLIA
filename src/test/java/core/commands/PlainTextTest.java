package core.commands;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlainTextTest {

    private static final List<String> NAMES = List.of("help", "weather", "weather.city", "settings", "ai", "qr.make", "time", "quit");

    @Test
    void aSwappedLetterIsATypo() {
        assertEquals(Optional.of("help"), SearchingManager.closestCommand("hepl", NAMES));
    }

    @Test
    void aMissingLetterIsATypo() {
        assertEquals(Optional.of("weather"), SearchingManager.closestCommand("wether", NAMES));
    }

    @Test
    void longWordsMayHaveTwoMistakes() {
        assertEquals(Optional.of("settings"), SearchingManager.closestCommand("setitngs", NAMES));
    }

    @Test
    void shortWordsGoToTheModel() {
        assertEquals(Optional.empty(), SearchingManager.closestCommand("hi", NAMES));
    }

    @Test
    void ordinaryWordsGoToTheModel() {
        assertEquals(Optional.empty(), SearchingManager.closestCommand("hello", NAMES));
        assertEquals(Optional.empty(), SearchingManager.closestCommand("thanks", NAMES));
        assertEquals(Optional.empty(), SearchingManager.closestCommand("привет", NAMES));
        assertEquals(Optional.empty(), SearchingManager.closestCommand("שלום", NAMES));
        assertEquals(Optional.empty(), SearchingManager.closestCommand("погода", NAMES));
    }

    @Test
    void sentencesAndQuestionsGoToTheModel() {
        assertEquals(Optional.empty(), SearchingManager.closestCommand("what is the weather", NAMES));
        assertEquals(Optional.empty(), SearchingManager.closestCommand("weathr?", NAMES));
    }

    @Test
    void russianLayout() {
        assertEquals(Optional.of("help"), SearchingManager.closestCommand("рудз", NAMES));
        assertEquals(Optional.of("weather"), SearchingManager.closestCommand("цуферук", NAMES));
        assertEquals(Optional.of("qr.make"), SearchingManager.closestCommand("йкюьфлу", NAMES));
    }

    @Test
    void russianLayoutWithATypo() {
        assertEquals(Optional.of("help"), SearchingManager.closestCommand("рулщ", NAMES));
    }

    @Test
    void ukrainianLayout() {
        assertEquals(Optional.of("settings"), SearchingManager.closestCommand("іуеештпі", NAMES));
    }

    @Test
    void germanLayoutSwapsYAndZ() {
        assertEquals(Optional.of("time.zone"), SearchingManager.closestCommand("time.yone", List.of("time.zone")));
    }

    @Test
    void frenchLayout() {
        assertEquals(Optional.of("qr.make"), SearchingManager.closestCommand("ar:,qke", NAMES));
    }

    @Test
    void polishLetters() {
        assertEquals(Optional.of("help"), SearchingManager.closestCommand("hęłp", NAMES));
    }

    @Test
    void distanceCountsASwapAsOneEdit() {
        assertEquals(1, SearchingManager.distance("hepl", "help"));
        assertEquals(0, SearchingManager.distance("help", "help"));
        assertEquals(4, SearchingManager.distance("", "help"));
    }

    @Test
    void theModelGetsANoteAboutALikelyCommand() {
        assertEquals("цуферук\n(MultiCLIA note: this is probably the command \"weather\", mistyped or typed in another keyboard layout. Do not run any action. Reply done with: Did you mean weather?)",
                SearchingManager.askText(" цуферук ", Optional.of("weather")));
        assertEquals("hi", SearchingManager.askText("hi", Optional.empty()));
    }
}
