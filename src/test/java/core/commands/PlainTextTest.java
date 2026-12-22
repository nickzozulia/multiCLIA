package core.commands;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlainTextTest {

    @Test
    void aSentenceIsPlainText() {
        assertTrue(SearchingManager.isPlainText("what is the weather in Kyiv"));
    }

    @Test
    void aOneWordQuestionIsPlainText() {
        assertTrue(SearchingManager.isPlainText("why?"));
    }

    @Test
    void aOneWordTypoIsNotPlainText() {
        assertFalse(SearchingManager.isPlainText("hepl"));
    }

    @Test
    void spacesAroundOneWordDoNotMakeItPlainText() {
        assertFalse(SearchingManager.isPlainText("  hepl  "));
    }
}
