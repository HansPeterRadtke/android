package com.hans.android.adaptivekeyboard;
import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;
public class SixWordPredictionsTest {
    @Test public void allSixAreSingleWordCandidatesRankedByEvidence() {
        PredictionModel model=new PredictionModel();
        List<String> observed=List.of("there","now","today","later","again","here","tomorrow");
        for(String next:observed)model.learnTyped(next,"hello","greetings");
        List<String> candidates=model.predictPersonal("","hello","greetings","en",6);
        assertEquals(6,candidates.size());
        assertEquals(6,new HashSet<>(candidates).size());
        for(String word:candidates)assertTrue(PersonalNextWords.valid(word));
        List<String> all=model.predict("","hello","greetings",Map.of("extra",999.0),"en",6);
        assertEquals(6,all.size());
        assertEquals(candidates,all);
        assertEquals(3,model.predict("","hello","greetings").size());
    }
    @Test public void fallbackCanPopulateSixWithoutInventingPhrases() {
        PredictionModel model=new PredictionModel();
        Map<String,Double> scores=Map.of("one",120.0,"two",110.0,"three",100.0,
            "four",90.0,"five",80.0,"six",70.0,"seven",60.0);
        List<String> all=model.predict("","unknown","",scores,"en",6);
        assertEquals(6,all.size());
        assertEquals(6,new HashSet<>(all).size());
        assertFalse(all.stream().anyMatch(w->w.contains(" ")));
    }
    @Test public void sixOpeningWordsSurvivePersonalHistoryBackfill() {
        PredictionModel model=new PredictionModel();
        for(String word:List.of("Hallo","Guten","Ich","Wir","Du","Danke","Bitte"))
            model.learnTyped(word,"","");
        // The legacy API must not poison six-slot cache ordering.
        List<String> legacy=model.predictPersonal("","","","de");
        List<String> six=model.predictPersonal("","","","de",6);
        assertEquals(6,six.size());
        assertEquals(3,legacy.size());
        assertEquals(legacy,six.subList(0,3));
    }
}
