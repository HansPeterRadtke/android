package com.hans.android.adaptivekeyboard;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public final class SuggestionSlotsTest {
    @Test public void bothRowsExposeAllSixDistinctRanks() {
        assertEquals(6,SuggestionSlots.COUNT);
        List<Integer> actual=new ArrayList<>();
        for(int i=0;i<SuggestionSlots.COUNT;i++)actual.add(SuggestionSlots.rankForPosition(i));
        assertEquals(List.of(1,0,2,4,3,5),actual);
        assertEquals(6,new HashSet<>(actual).size());
    }
    @Test public void outOfBoundsCannotSelectAHiddenSlot() {
        try {SuggestionSlots.rankForPosition(6);fail("accepted seventh slot");}
        catch(IndexOutOfBoundsException expected) {}
        try {SuggestionSlots.rankForPosition(-1);fail("accepted negative slot");}
        catch(IndexOutOfBoundsException expected) {}
    }
    @Test public void statisticalRowNeverChangesWhenLlmArrives(){
        List<String> statistical=Arrays.asList("water","wine","milk","tea","coffee","juice");
        List<String> pending=SuggestionSlots.compose(statistical,Collections.emptyList());
        List<String> complete=SuggestionSlots.compose(statistical,Arrays.asList("Water","lemonade","soda","cola","juice"));
        assertEquals(Arrays.asList("water","wine","milk","","",""),pending);
        assertEquals(Arrays.asList("water","wine","milk","lemonade","soda","cola"),complete);
        assertEquals(pending.subList(0,3),complete.subList(0,3));
    }
    @Test public void missingStatisticalWordsCannotBeFilledWithLlmWords(){
        List<String> rows=SuggestionSlots.compose(Collections.singletonList("Wasser"),
            Arrays.asList("WASSER","Wein","Milch","Saft"));
        assertEquals(Arrays.asList("Wasser","","","Wein","Milch","Saft"),rows);
        assertEquals("",rows.get(SuggestionSlots.rankForPosition(0)));
        assertEquals("Wein",rows.get(SuggestionSlots.rankForPosition(4)));
    }
    @Test public void sixPersonalCandidatesStillLeaveThreeLlmSlots(){
        List<String> personal=Arrays.asList("a","b","c","d","e","f");
        List<String> rows=SuggestionSlots.compose(personal,Arrays.asList("x","y","z"));
        assertEquals(Arrays.asList("a","b","c","x","y","z"),rows);
    }
    @Test public void missingLlmWordsNeverPullInStatisticalBackfill(){
        assertEquals(Arrays.asList("a","b","c","x","",""),
            SuggestionSlots.compose(Arrays.asList("a","b","c","d","e","f"),Collections.singletonList("x")));
    }
}
