package com.hans.android.adaptivekeyboard;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class GemmaPromptTest {
    private static GemmaPrompt.Evidence ev(String w,int n,int p){
        return new GemmaPrompt.Evidence(w,n,0,p,0,0,.2);
    }
    @Test public void separatesActiveWordAndRetainsLastThreeSentences(){
        GemmaPrompt.Request r=GemmaPrompt.request("The first sentence is old. We checked the garage. It was cold. I need a scr","scr",Collections.emptyList(),Collections.emptyList());
        assertEquals("We checked the garage. It was cold. I need a",r.completed);
        assertEquals("scr",r.fragment);
        assertEquals(r.completed,r.prompt);
    }
    @Test public void completedSelectedWordIsNotMistakenForFragment(){
        GemmaPrompt.Request r=GemmaPrompt.request("I need a screwdriver ","",Collections.emptyList(),Collections.emptyList());
        assertEquals("I need a screwdriver",r.completed);
    }
    @Test public void punctuationRunsAreNotEmptySentences(){
        String s=GemmaPrompt.lastSentences("Old material. The first is ready!!!! The next is fine?! Now we can begin");
        assertEquals("The first is ready!!!! The next is fine?! Now we can begin",s);
    }
    @Test public void statisticsPrecedeTheTextAndOnlyRealEvidenceIsSent(){
        GemmaPrompt.Request r=GemmaPrompt.request("Bitte starte die neue Version von kz","kz",
            Arrays.asList(ev("KZV",60,20),ev("KZG",2,1),ev("invented",0,0)),
            Arrays.asList("KZV","KZG","wrong"));
        assertTrue(r.prompt.contains("KZV=20"));
        assertTrue(r.prompt.contains("KZG=1"));
        assertFalse(r.prompt.contains("invented"));
        assertTrue(r.prompt.endsWith("Bitte starte die neue Version von"));
        assertEquals(Arrays.asList("KZV","KZG"),r.candidates);
    }
    @Test public void evidenceAndContextAreBounded(){
        List<GemmaPrompt.Evidence> e=new ArrayList<>();
        for(int i=0;i<50;i++)e.add(ev("term"+i,1,1));
        String text=String.join(" ",Collections.nCopies(1000,"technical"));
        GemmaPrompt.Request r=GemmaPrompt.request(text,"",e,Collections.emptyList());
        assertTrue(r.completed.length()<=GemmaPrompt.MAX_CHARS);
        assertEquals(8,r.evidence.size());
    }
    @Test public void constraintsSupportGermanAndEnglishTypos(){
        assertTrue(GemmaPrompt.compatible("Schraubendreher","Schraubendreer"));
        assertTrue(GemmaPrompt.compatible("screwdriver","scredriver"));
        assertTrue(GemmaPrompt.compatible("Wasser","Wasesr"));
        assertTrue(GemmaPrompt.compatible("Blüten","Bluten"));
        assertTrue(GemmaPrompt.exact("Schraubendreher","sChRaU"));
        assertFalse(GemmaPrompt.compatible("water","nx"));
        assertFalse(GemmaPrompt.compatible("umbrella","xxbr"));
    }
    @Test public void confirmedHistoryCannotBeDisplaced(){
        GemmaPrompt.Request r=GemmaPrompt.request("Please deploy nx","nx",
            Arrays.asList(ev("NXQ",90,20),ev("NXR",3,1)),Collections.emptyList());
        List<String> upper=Arrays.asList("NXQ","NXName","NXOther");
        List<String> lower=GemmaPrompt.rankGenerated(upper,
            Arrays.asList(new GemmaPrompt.ScoredWord("nxq",0),
                new GemmaPrompt.ScoredWord("NXR",-1),
                new GemmaPrompt.ScoredWord("nxproject",-.1),new GemmaPrompt.ScoredWord("wrong",0)),r,3);
        assertEquals(Arrays.asList("nxproject","NXR"),lower);
        assertEquals(Arrays.asList("NXQ","NXName","NXOther","nxproject","NXR",""),
            SuggestionSlots.compose(upper,lower));
    }
    @Test public void modelCanAddWordNeverSeenBefore(){
        GemmaPrompt.Request r=GemmaPrompt.request("I need a scr","scr",
            Collections.singletonList(ev("screw",7,1)),Arrays.asList("screw","scraper"));
        List<String> lower=GemmaPrompt.rankGenerated(Collections.singletonList("screw"),
            Collections.singletonList(new GemmaPrompt.ScoredWord("screwdriver",-1)),r,3);
        assertEquals(Collections.singletonList("screwdriver"),lower);
        assertEquals(Arrays.asList("screw","","","screwdriver","",""),
            SuggestionSlots.compose(Collections.singletonList("screw"),lower));
    }
    @Test public void lowerRowNeverBackfillsWithUnscoredPersonalCandidates(){
        GemmaPrompt.Request r=GemmaPrompt.request("Please deploy nx","nx",
            Arrays.asList(ev("NXQ",90,20),ev("NXR",3,1)),Arrays.asList("NXQ","NXR"));
        assertTrue(GemmaPrompt.rankGenerated(Collections.emptyList(),Collections.emptyList(),r,3).isEmpty());
        List<String> lower=GemmaPrompt.rankGenerated(Collections.emptyList(),
            Arrays.asList(new GemmaPrompt.ScoredWord("NXQ",-10),new GemmaPrompt.ScoredWord("NXR",-1)),r,3);
        assertEquals(Arrays.asList("NXR","NXQ"),lower);
    }
    @Test public void fuzzyCorrectionsMustHaveARealCandidate(){
        GemmaPrompt.Request r=GemmaPrompt.request("I need a scredriver","scredriver",
            Collections.emptyList(),Collections.singletonList("screwdriver"));
        List<String> lower=GemmaPrompt.rankGenerated(Collections.emptyList(),
            Arrays.asList(new GemmaPrompt.ScoredWord("screwdriver",-2),
                new GemmaPrompt.ScoredWord("scredrivers",-1),
                new GemmaPrompt.ScoredWord("scredrivxr",-1)),r,3);
        assertTrue(lower.contains("screwdriver"));
        assertTrue(lower.contains("scredrivers"));
        assertFalse(lower.contains("scredrivxr"));
    }
    @Test public void invalidScoresAndDuplicatesNeverConsumeLowerSlots(){
        GemmaPrompt.Request r=GemmaPrompt.request("I need a ","",Collections.emptyList(),Collections.emptyList());
        List<String> lower=GemmaPrompt.rankGenerated(Arrays.asList("screw","tool","hammer"),
            Arrays.asList(new GemmaPrompt.ScoredWord("Screw",0),new GemmaPrompt.ScoredWord("wrench",-3),
                new GemmaPrompt.ScoredWord("WRENCH",-4),new GemmaPrompt.ScoredWord("pliers",-2),
                new GemmaPrompt.ScoredWord("chisel",-1),new GemmaPrompt.ScoredWord("saw",Double.NaN),
                new GemmaPrompt.ScoredWord("other",-9)),r,3);
        assertEquals(Arrays.asList("chisel","pliers","wrench"),lower);
    }
    @Test public void currentStatisticsAreRetrievedWithoutMutatingCounts(){
        PredictionModel m=new PredictionModel();
        m.addBaseWord("Nextcloud",1,"en");
        m.addBaseWord("NXQ",10,"en");
        m.learnTyped("NXQ","of","build");
        m.learnTyped("NXQ","of","build");
        m.learnTyped("NXR","of","build");
        List<GemmaPrompt.Evidence> e=m.gemmaEvidence("nx","of","build","en");
        assertEquals("NXQ",e.get(0).word);
        assertEquals(2,e.get(0).pair);
        assertEquals(2,e.get(0).triple);
        assertEquals(2,e.size());
        assertEquals(2,m.gemmaEvidence("nx","of","build","en").get(0).pair);
    }
    @Test public void realDictionarySuppliesInitialLetterTypo(){
        PredictionModel m=new PredictionModel();
        m.addBaseWord("screwdriver",1,"en");m.addBaseWord("Wasser",1,"de");
        m.addBaseWord("Blüten",2,"de");m.addBaseWord("screw",3,"en");
        assertTrue(m.gemmaSpellingCandidates("xcrewdriver","a","need","en",4).contains("screwdriver"));
        assertTrue(m.gemmaSpellingCandidates("Wasesr","Glas","ein","de",4).contains("Wasser"));
        assertTrue(m.gemmaSpellingCandidates("Bluten","viele","wachsen","de",4).contains("Blüten"));
    }
    @Test public void downloadRejectsUntrustedHostsAndWrongRanges()throws Exception{
        assertTrue(LocalModelStore.trustedHost("huggingface.co"));
        assertTrue(LocalModelStore.trustedHost("us.aws.cdn.hf.co"));
        assertFalse(LocalModelStore.trustedHost("huggingface.co.example.org"));
        assertFalse(LocalModelStore.trustedHost("evil-hf.co"));
        assertEquals(99,LocalModelStore.rangeEnd("bytes 50-99/100",50,100));
        for(String invalid:Arrays.asList("bytes 0-99/100","bytes 50-100/100","bytes 50-99/101","bytes 50-49/100","")){
            try{LocalModelStore.rangeEnd(invalid,50,100);fail(invalid);}
            catch(java.io.IOException expected){}
        }
    }
    @Test public void lfmArtifactHasSeparateImmutableIdentity(){
        assertEquals(149081056L,LocalModelStore.SIZE);
        assertEquals("e75f83268de11b2a1bcfab5f3b5c5c0c97569ddbbc0990aad88437e45b8ba292",LocalModelStore.SHA256);
        assertEquals("lfm-model-v1",LocalModelStore.DIRECTORY);
        assertNotEquals("gemma-model-v1",LocalModelStore.DIRECTORY);
        assertNotEquals("gemma_download_paused",LocalModelStore.PAUSE_KEY);
        assertTrue(LocalModelStore.MODEL_URL.endsWith("/03502067c64ce32ac4fe87b0cec0310a1a13d3e9/LFM2.5-230M-QAD-Q4_0.gguf"));
    }
}
