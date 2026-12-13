package com.hans.android.adaptivekeyboard;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ConfirmedUsesTest {
    @Test public void lifetimeCountsDecideExactCombinationAndCenterSlot(){
        PredictionModel p=new PredictionModel();
        for(int i=0;i<20;i++)p.learnTyped("winner","words","repeat");
        for(int i=0;i<10;i++)p.learnSelection("","winner","words","repeat");
        for(int i=0;i<12;i++)p.learnSelection("","runner","words","repeat");
        for(int i=0;i<8;i++)p.learnTyped("runner","words","repeat");
        for(int i=0;i<200;i++)p.learnTyped("runner","words","unrelated");
        List<String> row=SuggestionSlots.upper(p.predictPersonal("","words","repeat","en",6));
        assertEquals(List.of("winner","runner"),row);
        assertEquals("winner",row.get(SuggestionSlots.rankForPosition(1)));
        assertEquals("runner",row.get(SuggestionSlots.rankForPosition(0)));
        for(int i=0;i<11;i++)p.learnTyped("runner","words","repeat");
        assertEquals("runner",p.predictPersonal("","words","repeat","en",6).get(0));
    }
    @Test public void prefixFallbackCountsSelectionsExactlyOnce(){
        PredictionModel p=new PredictionModel();
        for(int i=0;i<20;i++)p.learnTyped("rarest","different","");
        for(int i=0;i<11;i++)p.learnSelection("ra","ranger","another","");
        assertEquals("rarest",p.predictPersonal("ra","new","context","en",6).get(0));
    }
    @Test public void pasteCountsEveryInsertedWordIncludingTheLastAndRepeats(){
        var uses=InsertedTextLearning.uses("before ","red red blue",false);
        assertEquals(List.of("red","red","blue"),uses.stream().map(InsertedTextLearning.Use::word).toList());
        assertEquals("before",uses.get(0).previous());
        assertEquals("before",uses.get(1).beforePrevious());
        assertEquals("red",uses.get(2).beforePrevious());
        assertEquals("red",uses.get(2).previous());
        assertEquals(List.of("unusual"),InsertedTextLearning.uses("un","usual",true).stream().map(InsertedTextLearning.Use::word).toList());
        assertEquals(List.of("new"),InsertedTextLearning.uses("old","new",false).stream().map(InsertedTextLearning.Use::word).toList());
        assertEquals(List.of("one",",","two","!","three"),InsertedTextLearning.uses("","one, two! three",false).stream().map(InsertedTextLearning.Use::word).toList());
        var next=InsertedTextLearning.uses("","one\ntwo",false);
        assertEquals("",next.get(1).previous());assertEquals(TokenHistory.START,next.get(1).tokenPrevious());
    }
    @Test public void localEditsAndCursorMovesAreNotPastes(){
        EditorInsertionReceipt receipt=new EditorInsertionReceipt();
        assertNull(receipt.observe("already there","",false));
        receipt.localInsert(0," new");
        assertNull(receipt.observe("already there new","",false));
        receipt.localDelete(1);assertNull(receipt.observe("already there ne","",false));
        assertNull(receipt.observe("already ","there ne",false));
        assertNull(receipt.observe("already there ne","",false));
        var a=receipt.observe("already there ne external paste","",false);
        assertEquals(" external paste",a.text());assertEquals("already there ne",a.left());
        assertNull(receipt.observe("already there ne external paste","",false));
        assertNull(receipt.observe("","",false));
        receipt.reset();assertNull(receipt.observe("other field","",false));
    }
}
