package com.hans.android.adaptivekeyboard;
import org.junit.Test;
import static org.junit.Assert.*;
public class SuggestionSpacingTest {
    @Test public void consecutiveSuggestionClicksInsertOnlyBetweenWords() {
        SuggestionSpacing s=new SuggestionSpacing();
        SuggestionSpacing.WordInsertion first=s.word("","","Hello");
        assertEquals("Hello",first.text);
        assertEquals(0,first.removePrefix);
        s.committedWord("",first);
        assertEquals("Hello ",s.predictionText("Hello"));
        assertTrue(s.pendingWord("Hello"));
        assertTrue(s.hasPendingManualBoundary());
        SuggestionSpacing.WordInsertion second=s.word("Hello","Hello","world");
        assertEquals(" world",second.text);
        assertEquals(0,second.removePrefix);
        s.committedWord("Hello",second);
        assertEquals("Hello world ",s.predictionText("Hello world"));
        SuggestionSpacing.WordInsertion third=s.word("Hello world","world","again");
        assertEquals(" again",third.text);
    }
    @Test public void punctuationImmediatelyAfterASelectedWordHasNoPrecedingSpace() {
        SuggestionSpacing s=new SuggestionSpacing();
        s.committedWord("",s.word("","","Hello"));
        s.committedSymbol("Hello",",",0);
        assertFalse(s.pendingWord("Hello,"));
        assertTrue(s.matches("Hello,"));
        assertEquals("Hello,",s.predictionText("Hello,"));
        SuggestionSpacing.WordInsertion next=s.word("Hello,","","world");
        assertEquals(" world",next.text);
        s.committedWord("Hello,",next);
        s.committedSymbol("Hello, world","!!!!",0);
        assertEquals(" again",s.word("Hello, world!!!!","","again").text);
    }
    @Test public void manuallyTypedSpacesAreNeverDuplicatedOrRemoved() {
        SuggestionSpacing s=new SuggestionSpacing();
        assertEquals("world",s.word("Hello ","","world").text);
        assertEquals("world",s.word("Hello  ","","world").text);
        s.committedWord("",s.word("","","hello"));
        s.clear();
        assertEquals("world",s.word("hello ","","world").text);
        assertEquals("world",s.word("hell","hell","world").text);
    }
    @Test public void manuallyTypedPunctuationGetsSpaceAfterNotBefore() {
        SuggestionSpacing s=new SuggestionSpacing();
        assertEquals(" world",s.word("Hello,","","world").text);
        assertEquals(" world",s.word("Hello!!!!","","world").text);
        assertEquals("world",s.word("Hello@","","world").text);
        assertEquals("world",s.word("Hello-","","world").text);
        assertEquals("world",s.word("Hello/","","world").text);
        assertEquals("world",s.word("Hello, ","","world").text);
    }
    @Test public void otherInputAndCursorNavigationCancelVirtualBoundaries() {
        SuggestionSpacing s=new SuggestionSpacing();
        s.committedWord("",s.word("","","hello"));
        assertEquals("hello ",s.predictionText("hello"));
        assertEquals("hello!",s.predictionText("hello!"));
        s.clear();
        assertEquals("hello",s.predictionText("hello"));
    }
    @Test public void nonSeparatorPunctuationInASelectionChainStaysAttached() {
        SuggestionSpacing s=new SuggestionSpacing();
        s.committedWord("",s.word("","","contact"));
        s.committedSymbol("contact","@",0);
        assertEquals("gmail",s.word("contact@","","gmail").text);
        s.committedWord("contact@",s.word("contact@","","gmail"));
        assertEquals(" domain",s.word("contact@gmail","gmail","domain").text);
    }
    @Test public void manuallyTypedLetterGetsExactlyOneSpaceAfterSelectedWord() {
        SuggestionSpacing s=new SuggestionSpacing();
        s.committedWord("",s.word("","","Hello"));
        assertEquals(" w",s.manualCharacter("Hello","w",false));
        assertEquals(" ü",s.manualCharacter("Hello","ü",false));
        assertEquals(" ß",s.manualCharacter("Hello","ß",false));
        assertEquals(" Ω",s.manualCharacter("Hello","Ω",false));
        assertEquals("w",s.manualCharacter("Hello ","w",false));
        assertEquals("w",s.manualCharacter("Hello w","w",false));
        assertEquals("w",s.manualCharacter("Hello","w",true));
        s.clear();
        assertFalse(s.hasPendingManualBoundary());
        assertEquals("w",s.manualCharacter("Hello","w",false));
    }
    @Test public void manuallyTypedNumberUsesTheSameDeferredSeparator() {
        SuggestionSpacing s=new SuggestionSpacing();
        s.committedWord("",s.word("","","Version"));
        assertEquals(" 2",s.manualCharacter("Version","2",false));
        assertEquals(" ９",s.manualCharacter("Version","９",false));
        assertEquals("2",s.manualCharacter("Version ","2",false));
        assertEquals("2",s.manualCharacter("Version","2",true));
        s.clear();
        assertEquals("2",s.manualCharacter("Version","2",false));
    }
    @Test public void directSpecialCharacterNeverGetsAnAutomaticLeadingSpace() {
        SuggestionSpacing s=new SuggestionSpacing();
        s.committedWord("",s.word("","","Hello"));
        for(String special:new String[]{",",".","!","!!!!","?","@","#","€","-","/","'","’","\n"})
            assertEquals(special,s.manualCharacter("Hello",special,false));
        s.committedSymbol("Hello",",",0);
        assertEquals("w",s.manualCharacter("Hello,","w",false));
        assertEquals("2",s.manualCharacter("Hello,","2",false));
    }
    @Test public void onlyTheFirstManualLetterOrDigitNeedsAnInsertedSpace() {
        SuggestionSpacing s=new SuggestionSpacing();
        s.committedWord("",s.word("","","Hello"));
        String first=s.manualCharacter("Hello","w",false);
        assertEquals(" w",first);
        s.clear();
        assertEquals("o",s.manualCharacter("Hello w","o",false));
        assertEquals("1",s.manualCharacter("Hello wo","1",false));
        assertEquals("Hello wo1","Hello w"+"o"+"1");
    }
    @Test public void selectingWordCompletionOnlyReplacesActualTypedPrefix() {
        SuggestionSpacing s=new SuggestionSpacing();
        SuggestionSpacing.WordInsertion plan=s.word("I want to ver","ver","version");
        assertEquals("version",plan.text);
        assertEquals(3,plan.removePrefix);
        s.committedWord("I want to ver",plan);
        assertEquals("I want to version ",s.predictionText("I want to version"));
    }
}
