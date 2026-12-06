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
}
