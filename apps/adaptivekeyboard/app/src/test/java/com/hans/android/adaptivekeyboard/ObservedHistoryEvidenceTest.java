package com.hans.android.adaptivekeyboard;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Counts supplied to a prompt must describe observed transitions, not a
 * guess about the origin of a historical word. */
public final class ObservedHistoryEvidenceTest {
    private static GemmaPrompt.Evidence item(PredictionModel p,String word){
        return p.observedContextHistory("the","check",12).stream()
            .filter(x->TextContext.normalize(x.word).equals(word)).findFirst().orElseThrow();
    }
    @Test public void actualSourcesRemainDistinctAcrossLearningAndUndo(){
        PredictionModel p=new PredictionModel();
        p.restoreWord("logs",12,3);p.restorePair("the","logs",10,2,3);
        p.restoreTriple("check","the","logs",6,1,2);
        GemmaPrompt.Evidence a=item(p,"logs");
        assertEquals(6,a.contextualCount());assertEquals(1,a.contextManual());
        assertEquals(2,a.contextSelected());assertEquals(3,a.contextUnknown());
        PredictionModel.Event m=p.learnTyped("logs","the","check");
        PredictionModel.Event s=p.learnSelection("","logs","the","check");
        p.learnTyped("logs","the","archive");
        a=item(p,"logs");assertEquals(8,a.triple);assertEquals(13,a.pair);
        assertEquals(2,a.contextManual());assertEquals(3,a.contextSelected());assertEquals(3,a.contextUnknown());
        p.undo(s);p.undo(m);a=item(p,"logs");
        assertEquals(6,a.triple);assertEquals(11,a.pair);
        assertEquals(1,a.contextManual());assertEquals(2,a.contextSelected());assertEquals(3,a.contextUnknown());
        GemmaPrompt.Evidence b=p.gemmaEvidence("","the","check","en").get(0);
        assertEquals(a.tripleManual,b.tripleManual);assertEquals(a.tripleSelected,b.tripleSelected);
    }
    @Test public void unknownLegacyObservationsAreNeverInventedAsManual(){
        PredictionModel p=new PredictionModel();p.restoreWord("logs",100,0);
        p.restorePair("the","logs",10);p.restoreTriple("check","the","logs",6);
        GemmaPrompt.Evidence a=item(p,"logs");assertEquals(0,a.contextManual());
        assertEquals(0,a.contextSelected());assertEquals(6,a.contextUnknown());
        p.restoreTriple("check","the","logs",6,5,4); // inconsistent source fields
        assertEquals(6,item(p,"logs").contextUnknown());
        p.restoreTriple("check","the","logs",6,1,4);
        assertEquals(1,item(p,"logs").contextUnknown());
    }
    @Test public void contextEvidenceIsNotRestrictedToSixStatisticalSlots(){
        PredictionModel p=new PredictionModel();
        String[] alternatives={"database","server","logs","archive","files","settings","network","configuration","output"};
        for(int i=0;i<alternatives.length;i++)for(int k=0;k<alternatives.length-i;k++)p.learnTyped(alternatives[i],"the","check");
        for(int i=0;i<100;i++)p.learnSelection("","weather","the","describe");
        List<GemmaPrompt.Evidence> h=p.observedContextHistory("the","check",12);
        assertEquals(9,h.size());assertEquals("database",h.get(0).word);
        assertEquals("output",h.get(8).word);assertTrue(h.stream().noneMatch(e->e.word.equals("weather")));
        assertEquals(6,p.gemmaEvidence("","the","check","en").size());
        assertTrue(p.observedContextHistory("the","unobserved",12).isEmpty());
        assertEquals(3,p.observedContextHistory("the","check",3).size());
        assertTrue(p.observedContextHistory("the","check",0).isEmpty());
    }
    @Test public void sourceEvidenceReplaysAndClearsWithExistingHistory(){
        PredictionModel early=new PredictionModel(),loaded=new PredictionModel();
        loaded.restoreWord("logs",6,0);loaded.restorePair("the","logs",6,2,0);
        loaded.restoreTriple("check","the","logs",6,2,0);
        PredictionModel.Event selected=early.learnSelection("","logs","the","check");
        PredictionModel.Event replayed=loaded.replay(selected,"logs");
        assertEquals(1,item(loaded,"logs").contextSelected());
        loaded.undo(replayed);assertEquals(0,item(loaded,"logs").contextSelected());
        assertEquals(4,item(loaded,"logs").contextUnknown());
        loaded.clearLearningData();assertTrue(loaded.observedContextHistory("the","check",12).isEmpty());
        loaded.learnTyped("logs","the","check");assertEquals(1,item(loaded,"logs").contextManual());
    }
}
