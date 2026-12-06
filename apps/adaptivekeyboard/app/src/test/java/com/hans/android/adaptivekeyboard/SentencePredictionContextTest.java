package com.hans.android.adaptivekeyboard;

import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

/** Real on-device assets and sentence contexts, never a canned dictionary fix. */
public final class SentencePredictionContextTest {
    private PredictionModel model() throws Exception {
        PredictionModel model=new PredictionModel();
        for(String lang:List.of("de","en")) {
            JSONArray words=new JSONObject(new String(Files.readAllBytes(
                Path.of("src/main/assets/"+lang+"_lexicon.json")),StandardCharsets.UTF_8))
                .getJSONArray("words");
            for(int i=0;i<words.length();i++)model.addBaseWord(words.getString(i),i,lang);
        }
        BaselineNgrams ngrams=new BaselineNgrams();
        for(String lang:List.of("de","en"))try(FileInputStream f=new FileInputStream(
                "src/main/assets/"+lang+"_next_words.ngram")) {ngrams.load(f,lang);}
        model.setBaselineNgrams(ngrams);
        model.prepareForUse();
        return model;
    }
    private SentenceAssociations associations() throws Exception {
        return new SentenceAssociations(new FileInputStream("src/main/assets/en_sentence_assoc.scx"));
    }
    private List<String> fusion(PredictionModel model,SentenceAssociations semantic,
                               PhraseTable phrase,ChimeEnglish neural,String context) {
        TextContext words=TextContext.fromBeforeCursor(context);
        List<String> phrases=phrase.nextWordCandidates(context,24);
        Map<String,Double> evidence=new HashMap<>(semantic.scoreCandidates(context,phrases,true));
        List<String> possible=new ArrayList<>();
        List<ChimeEnglish.Candidate> neuralChoices=neural.predict(context,10);
        for(int i=0;i<neuralChoices.size();i++) {
            possible.add(neuralChoices.get(i).word);
            evidence.merge(neuralChoices.get(i).word,Math.max(0.0,43.0-3.5*i),Double::sum);
        }
        for(Map.Entry<String,Double> e:semantic.scoreCandidates(context,possible).entrySet())
            evidence.merge(e.getKey(),e.getValue(),Double::sum);
        return model.predict(words.prefix,words.previous,words.beforePrevious,evidence,"en");
    }
    @Test public void downloadSentenceUsesEarlierVerbInsteadOfGenericBrandGuess() throws Exception {
        PredictionModel model=model();SentenceAssociations semantic=associations();
        PhraseTable phrases=new PhraseTable(new FileInputStream(
            "src/main/assets/en_phrase_pairs.ngram"),"en");
        ChimeEnglish neural=new ChimeEnglish(new FileInputStream("src/main/assets/chime_en.ltc"));
        String context="I downloaded the new ";
        List<String> baseline=model.predict("","new","the",Collections.emptyMap(),"en");
        assertTrue("Previous ranker misses downloaded version",!baseline.contains("version"));
        List<String> ranked=fusion(model,semantic,phrases,neural,context);
        assertEquals(3,ranked.size());
        assertTrue("The downloaded release should be a relevant candidate: "+ranked,
            ranked.contains("version"));
        assertFalse("An iPhone is not itself a downloaded software release: "+ranked,
            ranked.contains("iphone"));
        // An actual user-confirmed next word still outranks the population model.
        model.learnTyped("customword","new","the");
        assertEquals("customword",fusion(model,semantic,phrases,neural,context).get(0));
    }
    @Test public void evidenceComesFromLongContextNotFixedWordLookup() throws Exception {
        SentenceAssociations semantic=associations();
        assertTrue(semantic.size()>50000);
        assertEquals("download",SentenceAssociations.stem("downloaded"));
        assertEquals("download",SentenceAssociations.stem("downloading"));
        assertEquals("download",SentenceAssociations.stem("download"));
        assertEquals("version",SentenceAssociations.stem("versions"));
        List<String> candidates=List.of("version","iphone","software","house");
        Map<String,Double> context=semantic.scoreCandidates("I downloaded the new ",candidates);
        assertTrue(context.getOrDefault("software",0.0)>context.getOrDefault("iphone",0.0));
        assertTrue(context.getOrDefault("version",0.0)>context.getOrDefault("iphone",0.0));
        assertTrue(semantic.scoreCandidates("",candidates).isEmpty());
    }
    @Test public void ordinaryOtherEnglishSentencesStillHaveCandidates() throws Exception {
        PredictionModel model=model();SentenceAssociations semantic=associations();
        PhraseTable phrases=new PhraseTable(new FileInputStream(
            "src/main/assets/en_phrase_pairs.ngram"),"en");
        ChimeEnglish neural=new ChimeEnglish(new FileInputStream("src/main/assets/chime_en.ltc"));
        for(String sentence:List.of("I am ","I want to ","I don't ","Happy birthday ",
             "I installed the new ","I bought the new ")) {
            List<String> results=fusion(model,semantic,phrases,neural,sentence);
            assertFalse("No next-word recommendation for "+sentence,results.isEmpty());
            for(String next:results)assertTrue("Not a real word: "+next,PersonalNextWords.valid(next));
        }
    }
}
