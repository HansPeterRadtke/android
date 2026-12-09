package com.hans.android.adaptivekeyboard;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PersonalContextPromptTest {
    private static void train(PredictionModel p,String phrase,int count,boolean selected){
        for(int i=0;i<count;i++){
            String a="",b="";
            for(GrammarTokens.Token token:GrammarTokens.tokenize(phrase)){
                if(!token.word)continue;
                if(selected)p.learnSelection("",token.text,a,b);
                else p.learnTyped(token.text,a,b);
                b=a;a=token.text;
            }
        }
    }
    private static GemmaPrompt.Request active(PredictionModel p,String before){
        TextContext tc=TextContext.fromBeforeCursor(before);
        String lang=LanguageContext.detect(before,p);
        List<GemmaPrompt.Evidence> evidence=p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,lang);
        return PersonalContextPrompt.request(p,before,tc,evidence,Arrays.asList("database","server","configuration"));
    }
    @Test public void noPersonalEvidenceKeepsPreviouslyVerifiedContext(){
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        for(String before:Arrays.asList("","I ","Ich ","Please check the ","Please check the dat")){
            TextContext tc=TextContext.fromBeforeCursor(before);
            GemmaPrompt.Request old=GemmaPrompt.contextStableRequest(p,before,tc,Collections.emptyList(),Collections.emptyList());
            GemmaPrompt.Request actual=PersonalContextPrompt.request(p,before,tc,Collections.emptyList(),Collections.emptyList());
            assertEquals(old.prompt,actual.prompt);
            assertEquals(old.completed,actual.completed);
            assertEquals(old.fragment,actual.fragment);
        }
    }
    @Test public void includesGenuineStrongTransitionsAndRetainsOtherCandidates(){
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        train(p,"Please check the database",20,false);
        train(p,"Please check the server",12,false);
        train(p,"Please check the garden",1,false);
        String before="Please check the ";
        GemmaPrompt.Request q=active(p,before);
        assertTrue(q.prompt.contains("check the database"));
        assertTrue(q.prompt.contains("check the server"));
        assertFalse(q.prompt.contains("check the garden"));
        assertTrue(q.prompt.endsWith("Please check the"));
        assertFalse(q.prompt.contains("words and frequencies:"));
        assertTrue(q.evidence.stream().anyMatch(x->TextContext.normalize(x.word).equals("garden")&&x.triple==1));
        assertTrue(q.candidates.contains("garden"));
    }
    @Test public void confirmedSelectedWordsRemainAvailableToModel(){
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        train(p,"Please check the SnapRAID",8,true);
        train(p,"Please check the archive",8,true);
        GemmaPrompt.Request q=active(p,"Please check the ");
        assertTrue(q.prompt.contains("check the SnapRAID"));
        assertTrue(q.prompt.contains("check the archive"));
        assertTrue(q.evidence.stream().anyMatch(x->x.word.equals("SnapRAID")&&x.selected==8));
        assertTrue(q.candidates.contains("SnapRAID"));
    }
    @Test public void unfinishedWordDoesNotChangeCompletedContext(){
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        train(p,"Please check the database",20,false);
        train(p,"Please check the server",12,false);
        GemmaPrompt.Request a=active(p,"Please check the ");
        GemmaPrompt.Request b=active(p,"Please check the dat");
        assertEquals(a.prompt,b.prompt);
        assertEquals(a.completed,b.completed);
        assertEquals("dat",b.fragment);
        assertTrue(b.candidates.contains("database"));
        assertTrue(b.candidates.stream().allMatch(x->GemmaPrompt.compatible(x,b.fragment)));
    }
    @Test public void exactSixModelCandidatesAreFilteredInTheirExistingOrder(){
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        GemmaPrompt.Request q=active(p,"Please check the ");
        List<String> upper=Arrays.asList("database","server","configuration");
        List<GemmaPrompt.ScoredWord> scores=new ArrayList<>();
        String[] words={"database","server","settings","configuration","logs","application"};
        for(int i=0;i<words.length;i++)scores.add(new GemmaPrompt.ScoredWord(words[i],-i));
        assertEquals(Arrays.asList("settings","logs","application"),GemmaPrompt.rankGenerated(upper,scores,q,3));
    }
}
