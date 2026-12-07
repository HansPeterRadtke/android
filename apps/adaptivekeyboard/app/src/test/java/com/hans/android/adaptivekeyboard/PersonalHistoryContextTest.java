package com.hans.android.adaptivekeyboard;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public final class PersonalHistoryContextTest {
    private static void train(PredictionModel p,String first,String second,String third){
        p.learnTyped(first,"","");
        p.learnTyped(second,first,"");
        p.learnSelection(third.substring(0,2),third,second,first);
    }
    private static GemmaPrompt.Request request(PredictionModel p,String before){
        TextContext tc=TextContext.fromBeforeCursor(before);
        String lang=LanguageContext.detect(before,p);
        List<GemmaPrompt.Evidence> evidence=p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,lang);
        return GemmaPrompt.personalizedRequest(p,before,tc,evidence,Arrays.asList("SnapRAID","Snapdragon","system"));
    }
    @Test public void actualEarlierTypedAndSelectedPhrasesConditionTheModel(){
        PredictionModel p=new PredictionModel();
        train(p,"archive","uses","SnapRAID");
        train(p,"archive","uses","SnapRAID");
        train(p,"garden","contains","roses");
        train(p,"garden","contains","roses");
        String before="The archive failed overnight. Please check the ";
        List<PredictionModel.PersonalPhrase> phrases=p.personalPhrases(before.trim());
        assertTrue(phrases.stream().anyMatch(x->x.text.equals("archive uses SnapRAID")&&x.count==2));
        assertFalse(phrases.stream().anyMatch(x->x.text.contains("roses")));
        GemmaPrompt.Request r=request(p,before+"Sn");
        assertTrue(r.prompt.contains("Previously used phrases: archive uses SnapRAID"));
        assertTrue(r.prompt.endsWith("Please check the"));
        assertEquals("Sn",r.fragment);
        assertEquals(request(p,before+"Sna").prompt,r.prompt);
        assertEquals(request(p,before+"Snap").prompt,r.prompt);
        TextContext tc=TextContext.fromBeforeCursor(before+"Sn");
        List<GemmaPrompt.Evidence> e=p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,"en");
        assertEquals(GemmaPrompt.contextStableRequest(p,before+"Sn",tc,e,Arrays.asList("SnapRAID","Snapdragon","system")).candidates,r.candidates);
    }
    @Test public void unrelatedHistoryAndEmptyEditorDoNotChangeThePrompt(){
        PredictionModel p=new PredictionModel();
        train(p,"archive","uses","SnapRAID");
        train(p,"archive","uses","SnapRAID");
        for(String before:Arrays.asList("","The flowers bloom in summer. I need a w")){
            TextContext tc=TextContext.fromBeforeCursor(before);
            assertEquals(GemmaPrompt.contextStableRequest(p,before,tc,Collections.emptyList(),Collections.emptyList()).prompt,
                GemmaPrompt.personalizedRequest(p,before,tc,Collections.emptyList(),Collections.emptyList()).prompt);
        }
    }
    @Test public void undoAndClearInvalidateRetrievedPersonalPhrases(){
        PredictionModel p=new PredictionModel();
        train(p,"archive","uses","SnapRAID");
        p.learnTyped("archive","","");p.learnTyped("uses","archive","");
        PredictionModel.Event e=p.learnSelection("Sn","SnapRAID","uses","archive");
        String context="The archive failed overnight. Please check the";
        assertTrue(p.personalPhrases(context).stream().anyMatch(x->x.text.contains("SnapRAID")));
        p.undo(e);
        assertFalse(p.personalPhrases(context).stream().anyMatch(x->x.text.contains("SnapRAID")));
        p.clearLearningData();
        assertTrue(p.personalPhrases(context).isEmpty());
    }
    @Test public void selectedOnlyLegacyWordRemainsReachableAfterRestore(){
        PredictionModel p=new PredictionModel();
        p.restoreWord("SkyVault",0,3);
        List<GemmaPrompt.Evidence> evidence=p.gemmaEvidence("SkyV","the","open","en");
        assertTrue(evidence.stream().anyMatch(e->e.word.equals("SkyVault")&&e.typed==0&&e.selected==3));
        p.addBaseWord("Skyvault",10000,"en");
        assertTrue(p.gemmaEvidence("SkyV","the","open","en").stream().anyMatch(e->e.word.equals("SkyVault")));
    }
    @Test public void retrievalIsBoundedAndUsesOnlyRepeatedObservedSequences(){
        PredictionModel p=new PredictionModel();
        for(int i=0;i<20;i++)train(p,"archive","uses","Term"+i);
        // The observed pair "archive uses" is valid and repeated, while
        // each distinct third word has only been observed once.
        List<PredictionModel.PersonalPhrase> first=p.personalPhrases("The archive is down again");
        assertEquals(1,first.size());
        assertEquals("archive uses",first.get(0).text);
        assertEquals(20,first.get(0).count);
        for(int i=0;i<20;i++)train(p,"archive","uses","Term"+i);
        List<PredictionModel.PersonalPhrase> phrases=p.personalPhrases("The archive is down again");
        assertFalse(phrases.isEmpty());assertTrue(phrases.size()<=4);
        for(PredictionModel.PersonalPhrase phrase:phrases){
            assertEquals(2,phrase.count);
            assertTrue(phrase.words.size()==3);
            assertTrue(phrase.text.startsWith("archive uses Term"));
        }
    }
}
