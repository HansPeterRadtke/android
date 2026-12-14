package com.hans.android.adaptivekeyboard;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class GeneratedDiagnosticTest {
    static String fixture(){
        return "KontextTastatur 0.56.0 – Leistungsdiagnose\n"+
            "Model: LFM2.5 230M QAD Q4_0\nPrediction policy: context_statistics_symbols_054\n"+
            "Android API: 31\nCPU ABI: arm64-v8a\nAvailable logical processors: 8\n"+
            "Saved unique words: 1749\nConfirmed word uses: 7499\nManually typed uses: 2824\n"+
            "LLM-Laufzeit: Median 282 ms (20 Messungen), zuletzt 513 ms.\n"+
            "Tokenberechnung: 3 Batches, 22 Tokens, 0 wiederverwendete und 1 verworfene Pfade.\n"+
            "Kontext-Cache: 32 von 43 Tokens wiederverwendet.\n"+
            "Timing samples, oldest first (milliseconds; final six columns are counts):\n"+
            "sample,total,planning,editor,statistics,candidates,queue,model_start_jni_other,context,token_inference,selection,display,batches,tokens,reused_paths,pruned_paths,prompt_tokens,reused_context_tokens\n"+
            "1,254,56,1,2,6,12,1,19,128,22,7,1,14,0,0,26,25\n"+
            "2,292,56,2,4,9,6,1,22,165,24,2,1,15,0,0,27,26\n";
    }
    @Test public void actualReportIsNotAuthoredVocabulary(){
        String report=fixture();
        assertEquals(List.of(new GeneratedDiagnostic.Span(0,report.length())),GeneratedDiagnostic.spans(report));
        assertTrue(InsertedTextLearning.uses("",report,false).isEmpty());
        assertTrue(InsertedTextLearning.uses("pending",report,true).isEmpty());
        assertTrue(InsertedTextLearning.uses("",report.replace("\n","\r\n"),false).isEmpty());
        assertTrue(InsertedTextLearning.uses("",report.stripTrailing(),false).isEmpty());
    }
    @Test public void mixedPastePreservesOnlyRealLanguageAndDoesNotJoinAcrossReport(){
        String report=fixture();
        String mixed="one two\n"+report+"three three";
        var uses=InsertedTextLearning.uses("zero ",mixed,false);
        assertEquals(List.of("one","two","three","three"),uses.stream().map(InsertedTextLearning.Use::word).toList());
        assertEquals("",uses.get(2).previous());
        assertEquals(TokenHistory.START,uses.get(2).tokenPrevious());
        assertEquals("three",uses.get(3).previous());
        assertEquals(List.of("alpha","beta","gamma"),
            InsertedTextLearning.uses("","alpha\n"+report+"beta\n"+report+"gamma",false).stream().map(InsertedTextLearning.Use::word).toList());
    }
    @Test public void ordinaryTechnicalTextAndIncompleteReportsStillLearn(){
        assertTrue(GeneratedDiagnostic.spans(null).isEmpty());
        assertTrue(GeneratedDiagnostic.spans("I use tokens and statistics.").isEmpty());
        assertEquals(List.of("tokens","statistics"),InsertedTextLearning.uses("","tokens statistics",false).stream().map(InsertedTextLearning.Use::word).toList());
        String incomplete=fixture().replace("Android API: 31\n","");
        assertTrue(GeneratedDiagnostic.spans(incomplete).isEmpty());
        assertFalse(InsertedTextLearning.uses("",incomplete,false).isEmpty());
        assertTrue(GeneratedDiagnostic.spans("KontextTastatur 0.56.0 – Leistungsdiagnose\nThis is my own text").isEmpty());
    }
    @Test public void olderFourCountTableAndNoSampleReportsAreRecognized(){
        String old=fixture().replace("final six","final four").replace(",prompt_tokens,reused_context_tokens","")
            .replace(",26,25\n","\n").replace(",27,26\n","\n");
        assertTrue(InsertedTextLearning.uses("",old,false).isEmpty());
        String empty=fixture().substring(0,fixture().indexOf("1,254"));
        assertTrue(InsertedTextLearning.uses("",empty,false).isEmpty());
    }
}
