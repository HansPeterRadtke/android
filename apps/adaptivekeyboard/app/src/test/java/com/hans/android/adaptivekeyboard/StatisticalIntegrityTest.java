package com.hans.android.adaptivekeyboard;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class StatisticalIntegrityTest {
    @Test public void unrelatedContextsCannotChangeExactContextDistribution(){
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        for(int i=0;i<9;i++)p.learnTyped("town","to","go");
        for(int i=0;i<10;i++)p.learnTyped("work","to","go");
        List<String> expected=p.predictPersonal("","to","go","en",6);
        assertEquals(List.of("work","town"),expected);
        for(int i=0;i<80;i++)p.learnTyped("town","to","drive");
        assertEquals(expected,p.predictPersonal("","to","go","en",6));
        assertEquals("town",p.predictPersonal("","to","drive","en",6).get(0));
        GemmaPrompt.Evidence a=p.gemmaEvidence("","to","go","en").get(0);
        assertEquals("work",a.word);assertEquals(10,a.triple);
        assertTrue(a.recent>0.9);
        // Current recent preference still changes within the SAME context.
        for(int i=0;i<12;i++)p.learnSelection("","town","to","go");
        assertEquals("town",p.predictPersonal("","to","go","en",6).get(0));
    }
    @Test public void oldDatabaseUsesExactLifetimeUntilContextRecencyIsObserved(){
        PredictionModel p=new PredictionModel();
        p.restoreWord("work",10,0);p.restoreWord("town",89,0);
        p.restorePair("to","work",10);p.restorePair("to","town",89);
        p.restoreTriple("go","to","work",10);p.restoreTriple("go","to","town",9);
        p.restoreTriple("drive","to","town",80);
        p.restoreRecent("to",String.join("\u001f",Collections.nCopies(48,"town")));
        assertEquals("work",p.predictPersonal("","to","go","en",6).get(0));
        assertEquals(0.0,p.gemmaEvidence("","to","go","en").get(0).recent,0.0);
        p.restoreRecent(PredictionModel.recentContextKey("go","to"),
            String.join("\u001f",Collections.nCopies(9,"town")));
        assertEquals("town",p.predictPersonal("","to","go","en",6).get(0));
    }
    @Test public void selectedOnlyLegacyRecordRemainsInclusiveAfterManualUseAndUndo(){
        PredictionModel p=new PredictionModel();
        p.restoreWord("customword",0,5);
        PredictionModel.Event event=p.learnTyped("customword","","");
        GemmaPrompt.Evidence a=p.gemmaEvidence("","","","en").stream()
            .filter(x->x.word.equals("customword")).findFirst().orElseThrow();
        assertEquals(6,a.typed);assertEquals(5,a.selected);
        p.undo(event);
        a=p.gemmaEvidence("","","","en").stream().filter(x->x.word.equals("customword")).findFirst().orElseThrow();
        assertEquals(5,a.typed);assertEquals(5,a.selected);
    }
    @Test public void snapshotReplayAndUndoRestoreBothRealRecencyWindows(){
        PredictionModel p=new PredictionModel(),snapshot=new PredictionModel();
        for(int i=0;i<48;i++)snapshot.learnTyped("work","to","go");
        PredictionModel.Event original=p.learnSelection("","town","to","go");
        assertNull(original.oldestEvicted);
        PredictionModel.Event replay=snapshot.replay(original,"town");
        assertEquals("work",replay.oldestEvicted);assertEquals("work",replay.oldestContextEvicted);
        assertEquals(original.timestamp,replay.timestamp);
        assertSame(original.diskUndo,replay.diskUndo);
        snapshot.undo(replay);
        assertEquals(List.of("work"),snapshot.predictPersonal("","to","go","en",6));
        GemmaPrompt.Evidence a=snapshot.gemmaEvidence("","to","go","en").get(0);
        assertEquals(48,a.triple);assertEquals(1.0,a.recent,1e-10);
    }
    @Test public void actualDelimiterConfirmsOnlyTheAuthoredWord(){
        TypedWordDraft d=new TypedWordDraft();
        d.observe("existing words","",false);
        assertNull(d.finishAt("existing words",true,false));
        d.append("x");
        assertNull(d.finishAt("different text",true,false));
        d.observe("The code is ","",false);
        d.append("1");d.append("2");d.append("3");
        TextContext c=d.finishAt("The code is 123",true,false);
        assertEquals("123",c.prefix);assertEquals("is",c.previous);assertEquals("code",c.beforePrevious);
        assertNull(d.finishAt("The code is 123",true,false));
        d.append("4");assertNull(d.finishAt("The code is 1234",false,false));
        d.append("5");assertNull(d.finishAt("The code is 12345",true,true));
    }
    @Test public void tokenUndoAfterSnapshotRetainsTheEvictedObservation(){
        TokenHistory original=new TokenHistory(),loaded=new TokenHistory();
        for(int i=0;i<48;i++)loaded.learn("go","work");
        TokenHistory.Event old=original.learn("go","town");
        TokenHistory.Event replay=loaded.replay(old);
        assertEquals("work",replay.evicted);
        loaded.undo(replay);
        assertEquals(List.of("work"),loaded.predict("go","",6));
    }
}
