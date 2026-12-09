package com.hans.android.adaptivekeyboard;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SentenceBoundaryPredictionTest {
    @Test public void strongestMarkWinsWithoutBonusAndUpperWordsAreRemoved(){
        GemmaPrompt.Request r=GemmaPrompt.request("The result is correct ","",Collections.emptyList(),Collections.emptyList())
            .withSymbols("",Collections.emptyList());
        List<GemmaPrompt.ScoredWord> scored=Arrays.asList(
            new GemmaPrompt.ScoredWord(".",-0.1),new GemmaPrompt.ScoredWord("is",-1),
            new GemmaPrompt.ScoredWord("to",-2),new GemmaPrompt.ScoredWord("now",-3),
            new GemmaPrompt.ScoredWord("of",-4),new GemmaPrompt.ScoredWord("today",-5));
        assertEquals(Arrays.asList(".","now","today"),GemmaPrompt.rankGenerated(
            Arrays.asList("is","to","of"),scored,r,3));
    }
    @Test public void marksDoNotOverrideMoreProbableWordOrDuplicateUpperRow(){
        GemmaPrompt.Request r=GemmaPrompt.request("Please check the ","",Collections.emptyList(),Collections.emptyList())
            .withSymbols("",Collections.emptyList());
        List<GemmaPrompt.ScoredWord> scored=Arrays.asList(
            new GemmaPrompt.ScoredWord("results",-0.1),new GemmaPrompt.ScoredWord(".",-3),
            new GemmaPrompt.ScoredWord(",",-4),new GemmaPrompt.ScoredWord("files",-5));
        assertEquals(Arrays.asList("results",",","files"),GemmaPrompt.rankGenerated(
            Arrays.asList("."),scored,r,3));
    }
    @Test public void noExactSymbolNoOpAndNoMarksInWordPrefix(){
        GemmaPrompt.Request r=GemmaPrompt.request("Really?","",Collections.emptyList(),Collections.emptyList())
            .withSymbols("?",Arrays.asList("?","?!","??","!"));
        assertEquals(Arrays.asList("?!","??"),r.symbolCandidates);
        assertEquals(Arrays.asList("?!","yes"),GemmaPrompt.rankGenerated(Collections.emptyList(),
            Arrays.asList(new GemmaPrompt.ScoredWord("?",-0.1),new GemmaPrompt.ScoredWord("?!",-0.2),
                new GemmaPrompt.ScoredWord("yes",-0.3)),r,3));
        GemmaPrompt.Request word=GemmaPrompt.request("Really? th","th",Collections.emptyList(),Arrays.asList("the","this"))
            .withSymbols("",Arrays.asList(".","!"));
        assertFalse(word.allowSymbols);
    }
    @Test public void learnedMarksRetrievedIndependentlyFromFrequentWords(){
        TokenHistory h=new TokenHistory();
        for(String word:Arrays.asList("the","a","and","is","of","for","with"))
            for(int i=0;i<12;i++)h.learn("result",word);
        h.learn("result",".");h.learn("result","!!!");
        List<String> marks=h.predictSymbols("result","",6);
        assertEquals(2,marks.size());assertTrue(marks.contains("."));assertTrue(marks.contains("!!!"));
        assertEquals(Collections.singletonList("!!!"),h.predictSymbols("result","!",6));
    }
}
