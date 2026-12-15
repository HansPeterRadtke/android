package com.hans.android.adaptivekeyboard;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CommaContextPredictionTest {
    @Test public void globalCommaCountsCannotConsumeEditorWordSlots(){
        TokenHistory h=new TokenHistory();
        for(int i=0;i<100;i++){h.learn(",","1");h.learn(",","0");h.learn(",","unrelated");}
        h.learn(",","\"");h.learn(",",")");
        var policy=PunctuationSuggestions.forEditor("Please check the file, ");
        assertEquals(List.of("\"",")"),h.predictForEditor(",","",3,policy::allows));
        assertTrue(h.predictForEditor(",","un",3,policy::allows).isEmpty());
        assertEquals(List.of("0","1","unrelated"),h.predict(",","",3));
        h.learn("!","continue");
        assertEquals(List.of("continue"),h.predictForEditor("!","",3,word->true));
    }
    @Test public void lexicalContextAcrossCommaRetainsActualCountsAndNumericLists(){
        PredictionModel p=new PredictionModel();
        for(int i=0;i<10;i++)p.learnTyped("please","file","the");
        for(int i=0;i<7;i++)p.learnTyped("weil","stimmt","Das");
        for(int i=0;i<5;i++)p.learnTyped("2","1","list");
        for(String text:List.of("the file,","the file, ","Das stimmt,","Das stimmt, ","list 1,","list 1, ")){
            TextContext c=TextContext.fromBeforeCursor(text);
            String expected=c.previous.equals("file")?"please":c.previous.equals("stimmt")?"weil":"2";
            assertEquals(expected,p.predictPersonal(c.prefix,c.previous,c.beforePrevious,"",3).get(0));
        }
    }
}
