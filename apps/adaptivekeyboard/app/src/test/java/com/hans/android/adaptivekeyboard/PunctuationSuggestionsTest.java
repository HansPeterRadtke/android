package com.hans.android.adaptivekeyboard;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PunctuationSuggestionsTest {
    @Test public void activeCommaAndSpaceAfterCommaNeverOfferAnotherComma(){
        for(String before:List.of("Hello,","Hello, ","Hello,  ","Hello,,","Hallo,\t")){
            var policy=PunctuationSuggestions.forEditor(before);
            for(String invalid:List.of(",",",,",";",":",".","!","?","…"))
                assertFalse(before+" -> "+invalid,policy.allows(invalid));
            assertTrue(policy.allows("world"));
            assertTrue(policy.allows("\""));
            assertTrue(policy.allows(")"));
        }
        assertTrue(PunctuationSuggestions.forEditor("Hello,\n").allows(","));
        assertTrue(PunctuationSuggestions.forEditor("Hello, again ").allows(","));
    }
    @Test public void realPunctuationRunsAndTechnicalSymbolsRemainPossible(){
        var bang=PunctuationSuggestions.forEditor("Really!");
        assertFalse(bang.allows("!"));assertTrue(bang.allows("!!"));
        assertTrue(bang.allows("!?"));
        assertTrue(PunctuationSuggestions.forEditor("Really?").allows("?!"));
        assertTrue(PunctuationSuggestions.forEditor("Wait.").allows("..."));
        assertFalse(PunctuationSuggestions.forEditor("Wait. ").allows("."));
        assertTrue(PunctuationSuggestions.forEditor("C+").allows("++"));
        assertTrue(PunctuationSuggestions.forEditor("Result: ").allows("€"));
        assertTrue(PunctuationSuggestions.forEditor("Fine ").allows("🎉"));
        assertFalse(PunctuationSuggestions.forEditor("Fine ").allows(",,"));
    }
    @Test public void invalidStatisticalMarksCannotConsumeCandidateBudget(){
        TokenHistory h=new TokenHistory();
        for(int i=0;i<100;i++){h.learn(",",",");h.learn(",",",,");h.learn(",",".");}
        h.learn(",","please");h.learn(",","check");h.learn(",","again");
        for(String before:List.of("Hello,","Hello, ")){
            var policy=PunctuationSuggestions.forEditor(before);
            var words=h.predict(",","",3,policy::allows);
            assertEquals(List.of("again","check","please"),words);
        }
        assertEquals(",",h.predict(",","",1).get(0)); // stored history is untouched
    }
    @Test public void neuralScoresCannotRestoreAnInvalidMark(){
        for(String before:List.of("Hello,","Hello, ")){
            String active=GrammarTokens.activeSymbol(before);
            var q=GemmaPrompt.request(before,"",Collections.emptyList(),Collections.emptyList())
                .withSymbols(active,List.of(",",",,",".","!"));
            assertTrue(q.symbolCandidates.isEmpty());
            var raw=List.of(new GemmaPrompt.ScoredWord(",",0),
                new GemmaPrompt.ScoredWord(",,",-.1),new GemmaPrompt.ScoredWord(".",-.2),
                new GemmaPrompt.ScoredWord("please",-3),new GemmaPrompt.ScoredWord("check",-4));
            assertEquals(List.of("please","check"),GemmaPrompt.rankGenerated(List.of(),raw,q,3));
        }
    }
}
