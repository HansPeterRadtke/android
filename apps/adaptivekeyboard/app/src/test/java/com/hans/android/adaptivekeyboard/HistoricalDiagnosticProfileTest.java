package com.hans.android.adaptivekeyboard;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class HistoricalDiagnosticProfileTest {
    // Representative pre-0.57 report with all six occurrences of "tokens"
    // and the precise diagnostic-context witnesses. Values are synthetic.
    private static final String REPORT="""
        KontextTastatur 0.55.0 – Leistungsdiagnose
        Model: LFM2.5 230M QAD Q4_0
        Prediction policy: context_statistics_symbols_054
        Android API: 35
        CPU ABI: arm64-v8a, armeabi-v7a, armeabi
        Available logical processors: 8
        Inference threads: 3
        Model status: LFM2.5 230M: geprüft, offline verfügbar
        Runtime: Lokale Laufzeit bereit
        CPU kernel: ARM64 DotProd
        Context chunk: 32 tokens
        Saved unique words: 333
        Confirmed word uses: 800
        Manually typed uses: 720
        Selected suggestion uses: 80
        Distinct independently typed words: 298
        Distinct selected-only words: 35
        Saved word pairs: 646
        Saved word triples: 580
        Pair target uses (typed / selected / older unknown): 720 / 80 / 0
        Triple target uses (typed / selected / older unknown): 584 / 57 / 0
        Saved distinct symbol runs: 15
        Saved symbol transitions: 209
        Confirmed symbol uses: 484
        LLM-Laufzeit: Median 374 ms (20 Messungen), zuletzt 480 ms.
        Letzte Vorhersage: Planung 56, Editor 4, Statistik 9, Kandidaten 19, Warteschlange 27, Modellstart/JNI/Rest 1, Kontext 113, Tokenberechnung 216, Auswahl 29, Anzeige 4 ms.
        Tokenberechnung: 1 Batches, 12 Tokens, 0 wiederverwendete und 1 verworfene Pfade.
        Kontext-Cache: 0 von 5 Tokens wiederverwendet.
        Timing samples, oldest first (milliseconds; final six columns are counts):
        sample,total,planning,editor,statistics,candidates,queue,model_start_jni_other,context,token_inference,selection,display,batches,tokens,reused_paths,pruned_paths,prompt_tokens,reused_context_tokens
        1,254,56,1,2,6,12,1,19,128,22,7,1,14,0,0,26,25
        """;
    private static List<PredictionModel.Event> observe(PredictionModel p,String message,boolean selected){
        List<PredictionModel.Event> events=new ArrayList<>();
        for(var use:InsertedTextLearning.uses("",message,false,Collections.emptyList())){
            if(use.symbol())continue;
            events.add(selected?p.learnSelection("",use.word(),use.previous(),use.beforePrevious()):
                p.learnTyped(use.word(),use.previous(),use.beforePrevious()));
        }
        return events;
    }
    private static GemmaPrompt.Evidence evidence(PredictionModel p,String word,String prev,String prev2){
        return p.gemmaEvidence(word,prev,prev2,"en").stream().filter(e->e.word.equalsIgnoreCase(word)).findFirst().orElseThrow();
    }
    @Test public void sixReportTokensAndFourTypedOccurrencesDoNotBecomeTopicEvidence(){
        PredictionModel p=new PredictionModel();
        observe(p,REPORT,false);
        Map<String,Integer> d=p.diagnosticTopicDiscounts();
        assertEquals(d.toString(),6,(int)d.getOrDefault("tokens",0));
        assertEquals(d.toString(),4,(int)d.getOrDefault("typed",0));
        assertEquals(d.toString(),3,(int)d.getOrDefault("symbol",0));
        assertEquals(d.toString(),2,(int)d.getOrDefault("editor",0));
        assertEquals(6,evidence(p,"tokens","context","reused").typed);
        assertEquals(1,evidence(p,"tokens","context","reused").triple);
        assertFalse(p.subjectTerms("en").stream().anyMatch(w->w.equalsIgnoreCase("tokens")));
        assertTrue(p.predictPersonal("","context","reused","en",6).stream().anyMatch(w->w.equalsIgnoreCase("tokens")));
    }
    @Test public void legitimateTechnicalUsageAndSelectedCountsRemainIntact(){
        PredictionModel p=new PredictionModel();
        for(int i=0;i<5;i++)observe(p,"I inspect authentication tokens.",false);
        observe(p,"I inspect authentication tokens.",true);
        assertTrue(p.diagnosticTopicDiscounts().isEmpty());
        assertTrue(p.subjectTerms("en").stream().anyMatch(w->w.equalsIgnoreCase("tokens")));
        observe(p,REPORT,false);
        var e=evidence(p,"tokens","authentication","inspect");
        assertEquals(12,e.typed);
        assertEquals(1,e.selected);
        assertEquals(6,e.triple);
        assertEquals(5,e.tripleManual);
        assertTrue(p.subjectTerms("en").stream().anyMatch(w->w.equalsIgnoreCase("tokens")));
    }
    @Test public void numericObservationsRemainCandidatesButNotGlobalTopics(){
        PredictionModel p=new PredictionModel();
        for(int i=0;i<8;i++)observe(p,"The report contains 1749 entries.",false);
        for(int i=0;i<12;i++)observe(p,"We inspect router2 configuration.",false);
        assertFalse(p.subjectTerms("en").contains("1749"));
        assertTrue(p.subjectTerms("en").contains("router2"));
        assertEquals(8,evidence(p,"1749","contains","report").typed);
        assertTrue(p.predictPersonal("","contains","report","en",6).contains("1749"));
        observe(p,REPORT,false);
        assertEquals(1,(int)p.diagnosticTopicDiscounts().getOrDefault("leistungsdiagnose",0));
    }
    @Test public void requiresIndependentReportSignaturesAndKnownManualSource(){
        PredictionModel p=new PredictionModel();
        observe(p,"Saved unique words. Confirmed word uses. We use tokens.",false);
        assertTrue(p.diagnosticTopicDiscounts().isEmpty());
        p.clearLearningData();
        observe(p,REPORT,true);
        assertTrue(p.diagnosticTopicDiscounts().isEmpty());
        p.clearLearningData();
        for(var use:InsertedTextLearning.uses("",REPORT,false,Collections.emptyList())){
            if(!use.symbol()&&!use.previous().isEmpty()&&!use.beforePrevious().isEmpty())
                p.restoreTriple(TextContext.normalize(use.beforePrevious()),TextContext.normalize(use.previous()),
                    TextContext.normalize(use.word()),1);
        }
        assertTrue(p.diagnosticTopicDiscounts().isEmpty());
    }
    @Test public void restoreUndoAndRepeatedReportsInvalidateTheDerivedView(){
        PredictionModel p=new PredictionModel();
        var events=observe(p,REPORT,false);
        assertEquals(6,(int)p.diagnosticTopicDiscounts().get("tokens"));
        observe(p,REPORT.replace("32 tokens","24 tokens"),false);
        assertEquals(12,(int)p.diagnosticTopicDiscounts().get("tokens"));
        var sig=events.stream().filter(e->e.word.equals("processors")).findFirst().orElseThrow();
        p.undo(sig);
        // The minimum signature count conservatively limits the estimate.
        assertEquals(6,(int)p.diagnosticTopicDiscounts().get("tokens"));
        p.clearLearningData();assertTrue(p.diagnosticTopicDiscounts().isEmpty());
        Map<String,Integer> counts=new HashMap<>();
        for(var use:InsertedTextLearning.uses("",REPORT,false,Collections.emptyList())){
            if(use.symbol()||use.previous().isEmpty()||use.beforePrevious().isEmpty())continue;
            counts.merge(String.join("\u0001",TextContext.normalize(use.beforePrevious()),TextContext.normalize(use.previous()),TextContext.normalize(use.word())),1,Integer::sum);
        }
        for(var entry:counts.entrySet()){
            String[] k=entry.getKey().split("\u0001");
            p.restoreTriple(k[0],k[1],k[2],entry.getValue(),entry.getValue(),0);
        }
        assertEquals(6,(int)p.diagnosticTopicDiscounts().get("tokens"));
    }
}
