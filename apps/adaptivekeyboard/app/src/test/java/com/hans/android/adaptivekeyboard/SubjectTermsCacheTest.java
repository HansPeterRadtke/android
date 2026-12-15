package com.hans.android.adaptivekeyboard;

import java.lang.reflect.Method;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SubjectTermsCacheTest {
    private static void parity(PredictionModel model)throws Exception{
        Method m=PredictionModel.class.getDeclaredMethod("computeSubjectTerms",String.class);
        m.setAccessible(true);
        for(String lang:List.of("en","de")){
            Object expected=m.invoke(model,lang);
            assertEquals(expected,model.subjectTerms(lang));
            assertEquals(expected,model.subjectTerms(lang));
            model.subjectTerms(lang).clear();
            assertEquals(expected,model.subjectTerms(lang));
        }
    }
    @Test public void cacheMatchesRankingAcrossLearningRestorationAndUndo()throws Exception{
        PredictionModel p=new PredictionModel();
        for(String word:List.of("Blackview","Resource","Infra","Project","Router","Zentrale")){
            p.restoreWord(word,10,1);
        }
        parity(p);
        var typed=p.learnTyped("Blackview","check","please");parity(p);
        var selected=p.learnSelection("Res","Resource","check","please");parity(p);
        p.undo(selected);parity(p);
        p.undo(typed);parity(p);
        p.restoreWord("Blackview",100,1);parity(p);
        p.restorePair("<bos>","blackview",80);parity(p);
        p.addBaseWord("Resource",10,"en");parity(p);
        p.addBaseWord("Zentrale",10,"de");parity(p);
        p.clearLearningData();parity(p);
        assertTrue(p.subjectTerms("en").isEmpty());
        assertTrue(p.subjectTerms("de").isEmpty());
    }
    @Test public void cacheTracksDiagnosticDiscountChanges()throws Exception{
        PredictionModel p=new PredictionModel();
        p.restoreWord("tokens",100,0);
        parity(p);
        // Existing diagnostic fixture tests check the actual discount
        // semantics; this test independently checks cached-vs-live results
        // during each real historical observation.
        String report="Saved unique words: 1749\nConfirmed word uses: 7499\nManually typed uses: 2824\nSelected suggestion uses: 4675\nSaved word pairs: 4154\nSaved word triples: 3811\nConfirmed symbol uses: 1635";
        for(var use:InsertedTextLearning.uses("",report,false,List.of())){
            if(!use.symbol()){
                p.learnTyped(use.word(),use.previous(),use.beforePrevious());
                parity(p);
            }
        }
        p.clearLearningData();parity(p);
    }
}
