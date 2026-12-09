package com.hans.android.adaptivekeyboard;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public final class ContextPredictionTest {
    @Test public void actualTextIsNotRewrittenByPersonalFrequencyChanges(){
        String before="Please check the ";
        List<GemmaPrompt.Evidence> evidence=Arrays.asList(new GemmaPrompt.Evidence("archive",30,10,8,2,0,.2));
        GemmaPrompt.Request legacy=GemmaPrompt.request(before,"",evidence,Arrays.asList("database"));
        assertTrue(legacy.prompt.contains("frequencies:"));
        GemmaPrompt.Request direct=ContextPrediction.prepare(legacy,"en");
        assertEquals("Please check the",direct.prompt);
        assertEquals(legacy.candidates,direct.candidates);
        assertSame(legacy.evidence,direct.evidence);
        for(String suffix:Arrays.asList("a","ar","arch")){
            GemmaPrompt.Request typed=ContextPrediction.prepare(
                GemmaPrompt.request(before+suffix,suffix,evidence,Arrays.asList("archive")),"en");
            assertEquals(direct.prompt,typed.prompt);
            assertEquals(suffix,typed.fragment);
        }
        GemmaPrompt.Request next=ContextPrediction.prepare(
            GemmaPrompt.request(before+"archive ","",evidence,Arrays.asList("database")),"en");
        assertTrue(next.prompt.startsWith(direct.prompt+" "));
    }
    @Test public void independentBestMayAgreeButOtherSuggestionsRemainDistinct(){
        GemmaPrompt.Request req=ContextPrediction.prepare(GemmaPrompt.request("The result is ","",
            Collections.emptyList(),Collections.emptyList()),"en");
        List<GemmaPrompt.ScoredWord> raw=Arrays.asList(new GemmaPrompt.ScoredWord("correct",-1),
            new GemmaPrompt.ScoredWord("wrong",-2),new GemmaPrompt.ScoredWord("ready",-3),
            new GemmaPrompt.ScoredWord("useful",-4),new GemmaPrompt.ScoredWord("irrelevant",-9));
        List<String> upper=Arrays.asList("correct","wrong","good");
        List<String> lower=ContextPrediction.rank(req,raw,upper,3);
        assertEquals(Arrays.asList("correct","ready","useful"),lower);
        assertEquals(Arrays.asList("correct","wrong","good","correct","ready","useful"),
            SuggestionSlots.composeIndependent(upper,lower));
        assertEquals(3,SuggestionSlots.rankForPosition(4));
    }
    @Test public void noUnscoredFallbackOrExtremelyUnlikelyForcedWord(){
        GemmaPrompt.Request req=GemmaPrompt.request("We need ","",Collections.emptyList(),Arrays.asList("database"));
        assertEquals(Collections.singletonList("help"),ContextPrediction.rank(req,
            Arrays.asList(new GemmaPrompt.ScoredWord("help",-1),new GemmaPrompt.ScoredWord("nonsense",-7)),
            Arrays.asList("help"),3));
        assertTrue(ContextPrediction.rank(req,Collections.emptyList(),Collections.emptyList(),3).isEmpty());
    }
    @Test public void repeatedSequencesAreLimitedButExplicitPrefixesAreNot(){
        GemmaPrompt.Request req=GemmaPrompt.request("time will come time will come time will ","",
            Collections.emptyList(),Collections.emptyList());
        List<GemmaPrompt.ScoredWord> raw=Arrays.asList(new GemmaPrompt.ScoredWord("come",-1),
            new GemmaPrompt.ScoredWord("pass",-2));
        assertEquals(Collections.singletonList("pass"),
            ContextPrediction.rank(req,raw,Collections.emptyList(),3));
        GemmaPrompt.Request explicit=GemmaPrompt.request("time will come time will come time will co","co",
            Collections.emptyList(),Collections.emptyList());
        assertEquals(Collections.singletonList("come"),
            ContextPrediction.rank(explicit,raw,Collections.emptyList(),3));
        GemmaPrompt.Request repeat=GemmaPrompt.request("word word ","",Collections.emptyList(),Collections.emptyList());
        assertTrue(ContextPrediction.rank(repeat,Arrays.asList(new GemmaPrompt.ScoredWord("word",-1),
            new GemmaPrompt.ScoredWord("unrelated",-9)),Collections.emptyList(),3).isEmpty());
    }
    @Test public void punctuationAndKnownCorrectionsRemainModelScored(){
        GemmaPrompt.Request req=GemmaPrompt.request("What happened?","",Collections.emptyList(),Collections.emptyList())
            .withSymbols("?",Arrays.asList("?!???"));
        assertEquals(Arrays.asList("?!???","The"),ContextPrediction.rank(req,
            Arrays.asList(new GemmaPrompt.ScoredWord("?!???",-1),new GemmaPrompt.ScoredWord("?",0),
                new GemmaPrompt.ScoredWord("!",0),new GemmaPrompt.ScoredWord("The",-2)),Collections.emptyList(),3));
        GemmaPrompt.Request typo=GemmaPrompt.request("I need a scredriver","scredriver",Collections.emptyList(),
            Arrays.asList("screwdriver"));
        assertEquals(Collections.singletonList("screwdriver"),ContextPrediction.rank(typo,
            Arrays.asList(new GemmaPrompt.ScoredWord("screwdriver",-4),new GemmaPrompt.ScoredWord("anything",-1)),
            Collections.emptyList(),3));
    }
}
