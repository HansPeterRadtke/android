package com.hans.android.adaptivekeyboard;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;

public final class SymbolSequenceHistoryTest {
    private static final class Recorded implements SymbolSequenceHistory.Persistence {
        final List<String> changes=new ArrayList<>();
        @Override public void change(TokenHistory.Event event,int delta) {
            changes.add(delta+":"+event.before+":"+event.next);
        }
    }
    @Test public void fourExclamationMarksBecomeOneActualToken() {
        TokenHistory history=new TokenHistory();
        SymbolSequenceHistory run=new SymbolSequenceHistory();Recorded disk=new Recorded();
        String before="Hello";
        for(int n=0;n<4;n++){
            run.append(before,"!",history,disk);
            before+="!";
        }
        assertEquals(List.of("!!!!"),history.predict("Hello","",3));
        assertTrue(history.predict("Hello","!",3).contains("!!!!"));
        assertEquals(7,disk.changes.size());
        assertEquals(List.of("1:hello:!","-1:hello:!","1:hello:!!",
            "-1:hello:!!","1:hello:!!!","-1:hello:!!!","1:hello:!!!!"),disk.changes);
        assertTrue(history.predict("!","",3).isEmpty());
    }
    @Test public void commaIsLearnedAsOneIndependentTokenThenWord() {
        TokenHistory history=new TokenHistory();
        SymbolSequenceHistory run=new SymbolSequenceHistory();Recorded disk=new Recorded();
        run.append("hello",",",history,disk);
        assertEquals(List.of(","),history.predict("hello","",3));
        run.clear();
        history.learn(",","world");
        assertEquals(List.of("world"),history.predict(TokenHistory.context("hello, ").previous,"",3));
        assertEquals(List.of("1:hello:,"),disk.changes);
    }
    @Test public void selectingLongerPunctuationReplacesPartialRun() {
        TokenHistory history=new TokenHistory();SymbolSequenceHistory run=new SymbolSequenceHistory();
        Recorded disk=new Recorded();
        run.append("Hello","!",history,disk);
        run.append("Hello!","!",history,disk);
        run.replace("Hello!!","!!!!",history,disk);
        assertEquals(List.of("!!!!"),history.predict("hello","",3));
        assertEquals("1:hello:!!!!",disk.changes.get(disk.changes.size()-1));
    }
    @Test public void backspaceUpdatesOrRemovesTheLearnedSequence() {
        TokenHistory history=new TokenHistory();SymbolSequenceHistory run=new SymbolSequenceHistory();
        Recorded disk=new Recorded();
        run.append("Hello","!",history,disk);
        run.append("Hello!","!",history,disk);
        run.append("Hello!!","!",history,disk);
        run.afterBackspace("Hello!!!",history,disk);
        assertEquals(List.of("!!"),history.predict("hello","",3));
        run.afterBackspace("Hello!!",history,disk);
        assertEquals(List.of("!"),history.predict("hello","",3));
        run.afterBackspace("Hello!",history,disk);
        assertTrue(history.predict("hello","",3).isEmpty());
    }
    @Test public void cursorMoveDoesNotRetractAnotherObservation() {
        TokenHistory history=new TokenHistory();SymbolSequenceHistory run=new SymbolSequenceHistory();
        Recorded disk=new Recorded();
        run.append("hello","!",history,disk);
        run.clear();
        run.append("hello! other","!",history,disk);
        assertEquals(List.of("!"),history.predict("hello","",3));
        assertEquals(List.of("!"),history.predict("other","",3));
    }
}
