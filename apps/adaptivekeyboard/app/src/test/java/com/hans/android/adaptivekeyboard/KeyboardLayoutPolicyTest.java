package com.hans.android.adaptivekeyboard;
import static org.junit.Assert.*;
import org.junit.Test;
public final class KeyboardLayoutPolicyTest {
    @Test public void predictionsRemainVisibleInSymbolsAndLetters() {
        assertTrue(KeyboardLayoutPolicy.predictsIn("letters"));
        assertTrue(KeyboardLayoutPolicy.predictsIn("symbols"));
        for(String mode:new String[]{"clipboard","emoji","numbers","gif"})
            assertFalse(KeyboardLayoutPolicy.predictsIn(mode));
    }
    @Test public void onlyActualSpaceResetsSymbolPageToLetters() {
        assertEquals("letters",KeyboardLayoutPolicy.afterDelimiter("symbols"," "));
        for(String symbol:new String[]{"!","?",".","@","€","…",",","-","\n"})
            assertEquals("symbols",KeyboardLayoutPolicy.afterDelimiter("symbols",symbol));
        assertEquals("letters",KeyboardLayoutPolicy.afterDelimiter("letters"," "));
        assertEquals("clipboard",KeyboardLayoutPolicy.afterDelimiter("clipboard"," "));
    }
}
