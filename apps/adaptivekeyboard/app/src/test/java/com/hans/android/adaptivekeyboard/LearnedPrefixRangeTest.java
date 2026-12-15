package com.hans.android.adaptivekeyboard;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LearnedPrefixRangeTest {
    @Test public void learnedRangeIncludesAllMatchesAndKeepsLifetimeOrderAndUndo(){
        PredictionModel p=new PredictionModel();
        for(String word:List.of("aardvark","Blackbird","blackberry","Blackview","Blackstone","blizzard","zebra"))
            p.restoreWord(word,2,0);
        p.restoreWord("Blackview",8,0);
        p.restoreWord("blackberry",4,0);
        List<String> expected=p.predictPersonal("bla","unknown","context","en",6);
        assertEquals(4,expected.size());
        assertEquals("blackview",TextContext.normalize(expected.get(0)));
        assertEquals("blackberry",TextContext.normalize(expected.get(1)));
        assertEquals(Set.of("blackbird","blackberry","blackview","blackstone"),
            new HashSet<>(expected.stream().map(TextContext::normalize).toList()));
        var e=p.learnTyped("Blackbox","different","context");
        assertTrue(p.predictPersonal("bla","unknown","context","en",6).stream()
            .map(TextContext::normalize).anyMatch("blackbox"::equals));
        p.undo(e);
        assertEquals(expected,p.predictPersonal("bla","unknown","context","en",6));
        assertTrue(p.predictPersonal("zzzz","unknown","context","en",6).isEmpty());
    }
    @Test public void fuzzyCandidateScoresStillFollowConfirmedContext(){
        PredictionModel p=new PredictionModel();
        for(String word:List.of("server","service","serving","servant"))
            p.addBaseWord(word,800,"en");
        for(int i=0;i<5;i++)p.learnTyped("server","the","check");
        List<String> result=p.gemmaSpellingCandidates("sre","the","check","en",4);
        assertFalse(result.isEmpty());
        assertEquals("server",TextContext.normalize(result.get(0)));
        assertEquals(result,p.gemmaSpellingCandidates("sre","the","check","en",4));
    }
}
