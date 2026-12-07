package com.hans.android.adaptivekeyboard;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public final class ContinuousContextTest {
    private static GemmaPrompt.Request fresh(String header,String completed,String fragment,String... candidates){
        return new GemmaPrompt.Request(header+completed,completed,fragment,Collections.emptyList(),Arrays.asList(candidates));
    }
    @Test public void stableHeaderPreservesNewCandidatesAndRefreshesAfterSixWords(){
        PredictionModel p=new PredictionModel();
        GemmaPrompt.Session s=new GemmaPrompt.Session();
        String text="Please check the archive";
        GemmaPrompt.Request a=s.stabilize(p,1,fresh("First: ",text,"","file"),6);
        for(int i=0;i<5;i++){
            text+=" again";
            GemmaPrompt.Request b=s.stabilize(p,1,fresh("Updated: ",text,"","report"),6);
            assertEquals("First: "+text,b.prompt);
            assertEquals(Collections.singletonList("report"),b.candidates);
        }
        text+=" now";
        assertEquals("Updated: "+text,s.stabilize(p,1,fresh("Updated: ",text,""),6).prompt);
    }
    @Test public void editsNewSentencesAndDifferentEditorDoNotReuseOldHeader(){
        PredictionModel p=new PredictionModel();
        GemmaPrompt.Session s=new GemmaPrompt.Session();
        s.stabilize(p,1,fresh("First: ","Please check the archive",""),6);
        assertEquals("Edit: Please check the server",s.stabilize(p,1,fresh("Edit: ","Please check the server",""),6).prompt);
        assertEquals("New: Please check the server. Now",s.stabilize(p,1,fresh("New: ","Please check the server. Now",""),6).prompt);
        assertEquals("Other: Please check the server. Now again",s.stabilize(p,2,fresh("Other: ","Please check the server. Now again",""),6).prompt);
        s.clear();
        s.stabilize(p,1,fresh("Stale: ","Please check the server. Now again",""),6,()->false);
        assertEquals("Fresh: Please check the server. Now again please",s.stabilize(p,2,fresh("Fresh: ","Please check the server. Now again please",""),6).prompt);
    }
    @Test public void firstRelevantPhraseRefreshesOtherwiseStableHeader(){
        PredictionModel p=new PredictionModel();
        GemmaPrompt.Session s=new GemmaPrompt.Session();
        s.stabilize(p,1,fresh("Text: ","Please check the archive",""),6);
        String prompt="Previously used phrases: archive uses parity. Text: ";
        assertEquals(prompt+"Please check the archive again",s.stabilize(p,1,fresh(prompt,"Please check the archive again",""),6).prompt);
    }
    @Test public void softPenaltyDiscouragesRepeatedContentButNotExplicitCompletion(){
        List<GemmaPrompt.ScoredWord> words=Arrays.asList(new GemmaPrompt.ScoredWord("beautiful",0),new GemmaPrompt.ScoredWord("useful",-1));
        GemmaPrompt.Request r=fresh("","This beautiful text has beautiful words and","", "beautiful","useful");
        assertEquals(Arrays.asList("beautiful","useful"),GemmaPrompt.rankGenerated(Collections.emptyList(),words,r,3,0));
        assertEquals(Arrays.asList("useful","beautiful"),GemmaPrompt.rankGenerated(Collections.emptyList(),words,r,3,GemmaPrompt.REPETITION_STRENGTH));
        GemmaPrompt.Request typed=fresh("","This beautiful text has beautiful words and","beau","beautiful");
        assertEquals(Collections.singletonList("beautiful"),GemmaPrompt.rankGenerated(Collections.emptyList(),words,typed,3,GemmaPrompt.REPETITION_STRENGTH));
    }
    @Test public void commonFunctionWordsAreNotPunishedForOrdinaryRecurrence(){
        GemmaPrompt.Request r=fresh("","We should check what we have and decide how we","", "should");
        assertEquals(0.0,GemmaPrompt.repetitionPenalty(r,"have"),0.00001);
        assertTrue(GemmaPrompt.repetitionPenalty(r,"we")>0);
        GemmaPrompt.Request repeated=fresh("","We should check what we have and decide what we","", "have");
        assertTrue(GemmaPrompt.repetitionPenalty(repeated,"have")>0);
    }
}
