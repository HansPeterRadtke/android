package com.hans.android.adaptivekeyboard;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public final class BroaderPersonalHistoryTest {
    @Test public void independentlyTypedVocabularyOutsideTheImmediateContext(){
        PredictionModel p=new PredictionModel();
        p.restoreWord("results",20,2);
        p.restoreWord("information",20,20);
        assertTrue(p.authoredPrior("","inspect","must").isEmpty());
        Map<String,Double> v=p.vocabularyBias("en");
        assertTrue(v.get("results")>2);
        assertFalse(v.containsKey("information"));
        GemmaPrompt.Request r=GemmaPrompt.request("We must inspect ","",Collections.emptyList(),Collections.emptyList());
        List<GemmaPrompt.ScoredWord> words=Arrays.asList(new GemmaPrompt.ScoredWord("information",-1),
            new GemmaPrompt.ScoredWord("results",-2));
        assertEquals("results",GemmaPrompt.rankGenerated(Collections.emptyList(),words,r,3,1,
            Collections.emptyMap(),1.4,v,Collections.emptyMap(),.8).get(0));
        assertEquals(Collections.singletonList("information"),GemmaPrompt.rankGenerated(Collections.singletonList("results"),
            words,r,3,1,Collections.emptyMap(),1.4,v,Collections.emptyMap(),.8));
    }
    @Test public void observedTopicRelationsAreAvailableInBothDirections(){
        PredictionModel p=new PredictionModel();
        p.restoreWord("archive",5,0);
        p.restoreWord("SnapRAID",5,0);
        p.restoreWord("parity",5,0);
        p.restorePair("archive","uses",3);
        p.restorePair("uses","snapraid",3);
        p.restoreTriple("archive","uses","snapraid",3);
        p.restorePair("parity","archive",3);
        PredictionModel.BroaderHistory b=p.broaderHistory("The archive is currently unavailable","", "en");
        assertTrue(b.topics.containsKey("snapraid"));
        assertTrue(b.topics.containsKey("parity"));
        assertFalse(b.topics.containsKey("archive"));
        assertTrue(b.candidates.contains("SnapRAID"));
        assertFalse(p.broaderHistory("Unrelated words here","", "en").topics.containsKey("snapraid"));
        assertEquals(Collections.singletonList("SnapRAID"),p.broaderHistory("Please check the status","Sna","en").candidates);
    }
    @Test public void styleExamplesAreRecordedTriplesNotInventedPhrases(){
        PredictionModel p=new PredictionModel();
        for(String w:Arrays.asList("please","check","results","actual","numbers"))
            p.restoreWord(w,8,2);
        p.restoreWord("information",100,100);
        p.restoreTriple("please","check","results",5);
        p.restoreTriple("check","actual","numbers",3);
        p.restoreTriple("please","check","information",20);
        List<String> examples=p.styleExamples("en");
        assertEquals(2,examples.size());
        assertTrue(examples.contains("please check results"));
        assertTrue(examples.contains("check actual numbers"));
        assertFalse(examples.stream().anyMatch(x->x.contains("information")));
        GemmaPrompt.Request r=GemmaPrompt.request("We need the ","",Collections.emptyList(),Arrays.asList("results"));
        GemmaPrompt.Request q=GemmaPrompt.styleExamplesRequest(p,r,"en");
        assertTrue(q.prompt.endsWith(r.prompt));
        assertFalse(q.topicalExamples);
        assertEquals(r.completed,q.completed);
        assertEquals(r.candidates,q.candidates);
    }
    @Test public void stylesAndLexicalProfilesAreInvalidatedOnUndoAndClear(){
        PredictionModel p=new PredictionModel();
        PredictionModel.Event m=p.learnTyped("results","the","compare");
        assertTrue(p.vocabularyBias("en").containsKey("results"));
        p.undo(m);
        assertFalse(p.vocabularyBias("en").containsKey("results"));
        p.learnTyped("results","the","compare");
        p.clearLearningData();
        assertTrue(p.vocabularyBias("en").isEmpty());
        assertTrue(p.styleExamples("en").isEmpty());
        assertTrue(p.broaderHistory("Compare the","", "en").topics.isEmpty());
    }
    @Test public void broaderCandidatesRemainBoundedAndExactForTypedPrefixes(){
        PredictionModel p=new PredictionModel();
        p.restoreWord("SnapRAID",10,0);
        p.restoreWord("snapshot",10,0);
        GemmaPrompt.Request r=GemmaPrompt.request("Inspect Sna","Sna",Collections.emptyList(),Arrays.asList("snail","snap"));
        PredictionModel.BroaderHistory b=p.broaderHistory(r.completed,r.fragment,"en");
        GemmaPrompt.Request q=GemmaPrompt.broaderCandidates(p,r,Collections.emptyMap(),b,Collections.singletonList("snapshot"));
        assertEquals("SnapRAID",q.candidates.get(0));
        assertEquals("Sna",q.fragment);
        assertEquals(r.prompt,q.prompt);
        assertTrue(q.candidates.size()<=GemmaPrompt.MAX_CANDIDATES);
        List<GemmaPrompt.ScoredWord> raw=Arrays.asList(new GemmaPrompt.ScoredWord("snail",-2));
        assertEquals(Collections.singletonList("snail"),GemmaPrompt.rankGenerated(Collections.emptyList(),raw,q,3,1,
            Collections.emptyMap(),1.4,b.vocabulary,b.topics,.8));
    }
    @Test public void broadPriorDoesNotPromoteImplausibleUnrelatedWords(){
        PredictionModel p=new PredictionModel();
        p.restoreWord("database",10000,0);
        GemmaPrompt.Request r=GemmaPrompt.request("Drink a glass of ","",Collections.emptyList(),Collections.singletonList("database"));
        List<GemmaPrompt.ScoredWord> raw=Arrays.asList(new GemmaPrompt.ScoredWord("water",-1),new GemmaPrompt.ScoredWord("database",-10));
        assertEquals("water",GemmaPrompt.rankGenerated(Collections.emptyList(),raw,r,3,1,
            Collections.emptyMap(),1.4,p.vocabularyBias("en"),Collections.emptyMap(),.8).get(0));
    }
    @Test public void generalStyleHeaderDoesNotPreventFirstTopicRefresh(){
        PredictionModel p=new PredictionModel();
        for(String w:Arrays.asList("please","check","results"))p.restoreWord(w,8,0);
        p.restoreTriple("please","check","results",4);
        GemmaPrompt.Session s=new GemmaPrompt.Session();
        GemmaPrompt.Request r=new GemmaPrompt.Request("Message: We must inspect","We must inspect","",
            Collections.emptyList(),Collections.emptyList());
        GemmaPrompt.Request q=GemmaPrompt.styleExamplesRequest(p,r,"en");
        s.stabilize(p,1,q,6);
        GemmaPrompt.Request related=new GemmaPrompt.Request("archive uses parity.\n\nMessage: We must inspect the archive",
            "We must inspect the archive","",Collections.emptyList(),Collections.emptyList());
        GemmaPrompt.Request fresh=GemmaPrompt.styleExamplesRequest(p,related,"en");
        assertTrue(fresh.topicalExamples);
        assertEquals(fresh.prompt,s.stabilize(p,1,fresh,6).prompt);
    }
}
