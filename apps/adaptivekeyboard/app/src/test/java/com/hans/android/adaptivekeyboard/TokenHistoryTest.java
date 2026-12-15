package com.hans.android.adaptivekeyboard;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;

public class TokenHistoryTest {
    @Test public void symbolsAreRecordedWithoutPollutingTheLearnedWordDatabase() {
        TokenHistory history=new TokenHistory();
        PredictionModel words=new PredictionModel();
        for(String symbol:List.of("!","!!!","...","—","-","’","🎉","€","@","#","(","?")) {
            assertTrue(TokenHistory.isSymbol(symbol));
            assertNotNull(history.learn("hello",symbol));
            assertNull(words.learnTyped(symbol,"hello",""));
            assertNull(words.learnSelection("",symbol,"hello",""));
        }
        assertTrue(history.predict("hello","",3).stream().allMatch(TokenHistory::isSymbol));
        assertTrue(words.predictPersonal("","hello","","en").isEmpty());
        assertEquals(0,words.size());
        for(String noise:List.of(" ","a b"," word","word ","a b","! !","\n","@foo")) {
            assertFalse(TokenHistory.isSymbol(noise));
            assertNull(history.learn("hello",noise));
        }
    }
    @Test public void restorationPreservesLegitimateWordsAndOrdering() {
        String saved=String.join("\u001f","!","Grüße","! !","don't","E-Mail","!!!","R2D2");
        assertEquals(List.of("!","Grüße","don't","E-Mail","!!!","R2D2"),
            new java.util.ArrayList<>(TokenHistory.decode(saved)));
        TokenHistory history=new TokenHistory();
        history.restore(TokenHistory.START,"hallo",9);
        history.learn("hallo","welt");
        assertEquals(List.of("hallo"),history.predict("","",3));
        assertEquals(List.of("welt"),history.predict("hallo","",3));
    }

    @Test public void punctuationPrefixAndSubsequentWordsShareFullTokenContext() {
        TokenHistory t=new TokenHistory();
        t.learn("hello","!!!!");
        t.learn("!!!!","there");
        TokenHistory.Context editing=TokenHistory.context("hello!!");
        assertEquals("hello",editing.previous);
        assertEquals("!!",editing.prefix);
        assertEquals(List.of("!!!!"),t.predict(editing.previous,editing.prefix,3));
        TokenHistory.Context finished=TokenHistory.context("hello!!!! ");
        assertEquals("!!!!",finished.previous);
        assertEquals("",finished.prefix);
        assertEquals(List.of("there"),t.predict(finished.previous,finished.prefix,3));
        TokenHistory.Context comma=TokenHistory.context("hello, ");
        assertEquals(",",comma.previous);
        assertEquals("",comma.prefix);
    }
    @Test public void punctuationAlsoPredictsNextWordsBeforeSpaceIsEntered() {
        TokenHistory history=new TokenHistory();
        history.learn("again",",");
        history.learn(",","there");
        TokenHistory.Context editing=TokenHistory.context("again,");
        assertEquals("again",editing.previous);
        assertEquals(",",editing.prefix);
        assertEquals(List.of(","),history.predict(editing.previous,editing.prefix,3));
        assertEquals(List.of("there"),history.predict(editing.prefix,"",3));
        assertEquals(List.of(",","there"),SuggestionMixer.merge(
            history.predict(editing.previous,editing.prefix,3),
            history.predict(editing.prefix,"",3),3,""));
    }
    @Test public void lifetimeTokenCountsOutweighRecentObservations() {
        TokenHistory history=new TokenHistory();
        for(int i=0;i<60;i++)history.learn("well","then");
        assertEquals("then",history.predict("well","",3).get(0));
        for(int i=0;i<8;i++)history.learn("well","maybe");
        assertEquals("then",history.predict("well","",3).get(0));
        assertTrue(history.predict("else","",3).isEmpty());
    }
    @Test public void ordinaryPredecessorDoesNotHideObservedMarksBehindFrequentWords(){
        TokenHistory h=new TokenHistory();
        for(String word:List.of("one","two","three","four","five","six","seven"))
            h.restore("file",word,100);
        h.restore("file",",",8);h.restore("file",".",3);
        assertFalse(h.predict("file","",6).contains(","));
        var policy=PunctuationSuggestions.forEditor("the file ");
        assertEquals(List.of(",","."),
            h.predictForEditor("file","",6,true,policy::allows));
        assertEquals(List.of("please",",","check"),SuggestionMixer.personalAndSymbols(
            List.of("please","check","again"),
            h.predictForEditor("file","",6,true,policy::allows),3,""));
        assertEquals(6,h.predict("file","",6).size());
        assertTrue(h.predictForEditor("file","pr",6,true,policy::allows).isEmpty());
    }
    @Test public void nativeLearnedMarkBudgetRejectsInvalidCombinationsBeforeLimit(){
        TokenHistory h=new TokenHistory();
        for(String mark:List.of(",,",",,,",",,,,",",,,,,",",,,,,,",",,,,,,,"))
            h.restore("file",mark,100);
        h.restore("file",",)",1);
        var policy=PunctuationSuggestions.forEditor("file,");
        assertFalse(h.predictSymbols("file",",",6).contains(",)"));
        assertEquals(List.of(",)"),h.predictSymbols("file",",",6,policy::allows));
        // Valid global extensions also survive invalid local counts, without
        // rewriting any observed history.
        h.restore("other",",]",2);
        assertEquals(List.of(",)",",]"),h.predictSymbols("file",",",6,policy::allows));
        assertEquals(6,h.predictSymbols("file",",",6).size());
    }
}
