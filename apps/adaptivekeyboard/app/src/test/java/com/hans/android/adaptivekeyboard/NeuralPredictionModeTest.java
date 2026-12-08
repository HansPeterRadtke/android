package com.hans.android.adaptivekeyboard;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public final class NeuralPredictionModeTest {
    @Test public void existingInstallsDefaultToEarlierRankingWithSymbols(){
        assertSame(NeuralPredictionMode.CLASSIC,NeuralPredictionMode.fromStored(null));
        assertSame(NeuralPredictionMode.CLASSIC,NeuralPredictionMode.fromStored(""));
        assertSame(NeuralPredictionMode.CLASSIC,NeuralPredictionMode.fromStored("invalid"));
        assertTrue(NeuralPredictionMode.CLASSIC.symbols());
        assertFalse(NeuralPredictionMode.CLASSIC.extended());
    }
    @Test public void exactWordOnlyAndExpandedPoliciesAreExplicit(){
        assertSame(NeuralPredictionMode.ORIGINAL,NeuralPredictionMode.fromStored("original"));
        assertFalse(NeuralPredictionMode.ORIGINAL.symbols());
        assertFalse(NeuralPredictionMode.ORIGINAL.extended());
        assertSame(NeuralPredictionMode.EXTENDED,NeuralPredictionMode.fromStored("extended"));
        assertTrue(NeuralPredictionMode.EXTENDED.symbols());
        assertTrue(NeuralPredictionMode.EXTENDED.extended());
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
        GemmaPrompt.Request r=GemmaPrompt.contextStableRequest(p,text,tc,evidence,Collections.emptyList());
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
