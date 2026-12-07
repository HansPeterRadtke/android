package com.hans.android.adaptivekeyboard;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public final class AuthoredPreferenceTest {
    @Test public void manualContextIsStrongerThanRepeatedSelectedContext(){
        PredictionModel p=new PredictionModel();
        for(int i=0;i<2;i++)p.learnTyped("results","the","compare");
        for(int i=0;i<24;i++)p.learnSelection("","information","the","compare");
        Map<String,Double> prior=p.authoredPrior("","the","compare");
        assertTrue(prior.get("results")>2);
        assertFalse(prior.containsKey("information"));
        List<GemmaPrompt.ScoredWord> words=Arrays.asList(
            new GemmaPrompt.ScoredWord("information",-1),
            new GemmaPrompt.ScoredWord("results",-3));
        GemmaPrompt.Request req=GemmaPrompt.request("Compare the ","",
            Collections.emptyList(),Collections.emptyList());
        assertEquals("information",GemmaPrompt.rankGenerated(Collections.emptyList(),words,req,3,1).get(0));
        assertEquals("results",GemmaPrompt.rankGenerated(Collections.emptyList(),words,req,3,1,prior,1.4).get(0));
        assertEquals(Collections.singletonList("information"),GemmaPrompt.rankGenerated(Arrays.asList("results"),words,req,3,1,prior,1.4));
    }
    @Test public void undoAndClearRemoveSourceEvidence(){
        PredictionModel p=new PredictionModel();
        PredictionModel.Event m=p.learnTyped("results","the","compare");
        p.learnSelection("","results","the","compare");
        assertTrue(p.authoredPrior("","the","compare").containsKey("results"));
        p.undo(m);
        assertFalse(p.authoredPrior("","the","compare").containsKey("results"));
        p.learnTyped("results","the","compare");
        p.clearLearningData();
        assertTrue(p.authoredPrior("","the","compare").isEmpty());
    }
    @Test public void olderTransitionsAreUnknownAndOnlyGiveWeakLexicalEvidence(){
        PredictionModel p=new PredictionModel();
        p.restoreWord("results",7,2);
        p.restorePair("the","results",5);
        p.restoreTriple("compare","the","results",5);
        double weak=p.authoredPrior("","the","compare").get("results");
        assertTrue(weak>0&&weak<1);
        p.restorePairSource("the","results",3,2);
        p.restoreTripleSource("compare","the","results",3,2);
        assertTrue(p.authoredPrior("","the","compare").get("results")>weak);
    }
    @Test public void authoredCandidatesRemainModelScoredAndTypedPrefixesUnchanged(){
        PredictionModel p=new PredictionModel();
        p.learnTyped("results","the","compare");
        Map<String,Double> prior=p.authoredPrior("","the","compare");
        GemmaPrompt.Request r=GemmaPrompt.request("Compare the ","",
            Collections.emptyList(),Arrays.asList("information","details"));
        GemmaPrompt.Request q=GemmaPrompt.authoredCandidates(p,r,prior,Collections.emptyList());
        assertEquals("results",q.candidates.get(0));
        assertEquals(r.prompt,q.prompt);
        List<GemmaPrompt.ScoredWord> scored=Arrays.asList(new GemmaPrompt.ScoredWord("information",0));
        assertEquals(Collections.singletonList("information"),GemmaPrompt.rankGenerated(Collections.emptyList(),scored,q,3,1,prior,1.4));
        GemmaPrompt.Request typed=GemmaPrompt.request("Compare the res","res",Collections.emptyList(),Arrays.asList("results"));
        assertSame(typed,GemmaPrompt.authoredCandidates(p,typed,prior,Collections.emptyList()));
    }
}
