package com.hans.android.adaptivekeyboard;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public final class NeuralPredictionModeTest {
    @Test public void existingInstallsDefaultToDirectContextWithSymbols(){
        assertSame(NeuralPredictionMode.DIRECT,NeuralPredictionMode.fromStored(null));
        assertSame(NeuralPredictionMode.DIRECT,NeuralPredictionMode.fromStored(""));
        assertSame(NeuralPredictionMode.DIRECT,NeuralPredictionMode.fromStored("invalid"));
        assertTrue(NeuralPredictionMode.CLASSIC.symbols());
        assertSame(NeuralPredictionMode.DIRECT,NeuralPredictionMode.fromStored("extended"));
        assertTrue(NeuralPredictionMode.DIRECT.direct());
        assertFalse(NeuralPredictionMode.CLASSIC.direct());
    }
    @Test public void originalWordOnlyModeIsExplicitAndOldLfmPreferencesAreNotReused(){
        assertSame(NeuralPredictionMode.ORIGINAL,NeuralPredictionMode.fromStored("gemma034_words"));
        assertFalse(NeuralPredictionMode.ORIGINAL.symbols());
        assertSame(NeuralPredictionMode.DIRECT,NeuralPredictionMode.fromStored("original"));
        assertEquals("prediction_policy_048",NeuralPredictionMode.PREFERENCE);
    }
    @Test public void originalRankingUsesOnlyNativeScoresAndPreservesSymbolOption(){
        GemmaPrompt.Request q=GemmaPrompt.request("The result is ","",
            Collections.emptyList(),Collections.emptyList());
        List<GemmaPrompt.ScoredWord> raw=Arrays.asList(new GemmaPrompt.ScoredWord("correct",-1),
            new GemmaPrompt.ScoredWord("wrong",-2),new GemmaPrompt.ScoredWord("ready",-3),
            new GemmaPrompt.ScoredWord("!",-.5));
        assertEquals(Arrays.asList("correct","wrong","ready"),
            GemmaPrompt.rankRestored034(Collections.emptyList(),raw,q,3));
        assertEquals(Arrays.asList("wrong","ready"),
            GemmaPrompt.rankRestored034(Collections.singletonList("correct"),raw,q,3));
        assertEquals(Arrays.asList("!","correct","wrong"),
            GemmaPrompt.rankRestored034(Collections.emptyList(),raw,q.withSymbols("",Collections.emptyList()),3));
    }
    @Test public void classicRequestKeepsPersonalEvidenceWithoutExpandedExamples(){
        PredictionModel p=new PredictionModel();
        for(int i=0;i<4;i++){
            p.learnTyped("archive","","");
            p.learnTyped("uses","archive","");
            p.learnTyped("parity","uses","archive");
        }
        String text="Please check the archive uses ";
        TextContext tc=TextContext.fromBeforeCursor(text);
        List<GemmaPrompt.Evidence> evidence=p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,"en");
        GemmaPrompt.Request r=GemmaPrompt.request(text,tc.prefix,evidence,Collections.emptyList());
        assertTrue(r.prompt.endsWith("Please check the archive uses"));
        assertFalse(r.prompt.contains("\n\n"));
        assertTrue(r.candidates.contains("parity"));
        assertFalse(r.allowSymbols);
        GemmaPrompt.Request classic=r.withSymbols("",Collections.singletonList("?!???"));
        assertEquals(r.prompt,classic.prompt);
        assertEquals(r.candidates,classic.candidates);
        assertEquals(Collections.singletonList("?!???"),classic.symbolCandidates);
        assertTrue(classic.allowSymbols);
    }
}
