package com.hans.android.adaptivekeyboard;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LineContextTest {
    private static GemmaPrompt.Request request(PredictionModel p,String before){
        TextContext tc=TextContext.fromBeforeCursor(before);
        String lang=LanguageContext.detect(before,p);
        return PersonalContextPrompt.request(p,before,tc,p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,lang),Collections.emptyList());
    }
    @Test public void explicitLineBoundaryIsNotAnOrdinarySpace(){
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        String text="The new test has finished";
        assertEquals(text,request(p,text+" ").completed);
        assertEquals(text+"\n",request(p,text+"\n").completed);
        assertEquals(text+"\n\n  ",request(p,text+"\n\n  ").completed);
        assertNotEquals(request(p,text+" ").prompt,request(p,text+"\n").prompt);
        assertTrue(request(p,text+"\n\n  ").prompt.endsWith(text+"\n\n  "));
        assertEquals("",TextContext.fromBeforeCursor(text+"\n").previous);
        assertEquals("finished",TextContext.fromBeforeCursor(text+" ").previous);
    }
    @Test public void prefixAtNewLineKeepsExactlyTheSameCompletedContext(){
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        String before="Please check the backup.\n\n  ";
        for(String prefix:List.of("","T","Th","The")){
            GemmaPrompt.Request r=request(p,before+prefix);
            assertEquals(before,r.completed);assertEquals(prefix,r.fragment);
            assertEquals(request(p,before).prompt,r.prompt);
        }
    }
    @Test public void crlfAndCrAreActualSentenceBoundaries(){
        PredictionModel p=new PredictionModel();
        for(String separator:List.of("\n","\r\n","\r")){
            String base="The backup is done"+separator;
            assertTrue(GrammarTokens.isSentenceStart(base));
            TextContext tc=TextContext.fromBeforeCursor(base+"Please");
            assertEquals("Please",tc.prefix);assertEquals("",tc.previous);
            assertEquals(base,request(p,base+"Please").completed);
        }
    }
    @Test public void paragraphBreaksSurviveThreeSentenceLimit(){
        assertEquals("The second is ready.\nThe third is fine.\n\nNow we can begin\n\n  ",
            GemmaPrompt.lastSentences("Discard this sentence. The second is ready.\nThe third is fine.\n\nNow we can begin\n\n  "));
        String longText="Some text "+"a".repeat(2000)+"\n\n ";
        String bounded=GemmaPrompt.lastSentences(longText);
        assertTrue(bounded.length()<=GemmaPrompt.MAX_CHARS);assertTrue(bounded.endsWith("\n\n "));
        assertEquals("\n",GemmaPrompt.lastSentences("\n"));
    }
    @Test public void selectedWordUsesExistingSeparatorAndDoesNotInsertAnother(){
        SuggestionSpacing spacing=new SuggestionSpacing();
        for(String before:List.of("Message\n","Message\n  ","Message\r\n")){
            SuggestionSpacing.WordInsertion plan=spacing.word(before,"","Next");
            assertEquals("Next",plan.text);assertFalse(plan.addedSpace);assertEquals(0,plan.removePrefix);
        }
    }
}
