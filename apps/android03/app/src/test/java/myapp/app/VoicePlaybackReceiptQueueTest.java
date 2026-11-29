package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.List;

public class VoicePlaybackReceiptQueueTest {
  private static final String A="0123456789abcdef0123456789abcdef";
  private static final String B="abcdef0123456789abcdef0123456789";
  private VoicePlaybackTarget target(String turn, String stream, int generation, long connection) {
    return new VoicePlaybackTarget(turn,stream,generation,connection,true);
  }

  @Test public void laterPlaybackAndOutOfOrderAcksPreserveOtherProofs() {
    VoicePlaybackReceiptQueue queue = new VoicePlaybackReceiptQueue();
    VoicePlaybackTarget first = target("old", A, 2, 5);
    VoicePlaybackTarget next = target("new", B, 2, 6);
    assertTrue(queue.retain(first)); assertTrue(queue.retain(next));
    assertFalse(queue.confirm("new", A, 2));
    assertFalse(queue.confirm("old", A, 3));
    assertFalse(queue.confirm("old", A, "2"));
    assertFalse(queue.confirm("old", A, 2.0));
    assertTrue(queue.confirm("new", B, 2));
    assertEquals(1,queue.snapshot().size());
    assertSame(first,queue.snapshot().get(0));
    assertTrue(queue.confirm("old", A, 2));
    assertFalse(queue.confirm("old", A, 2));
    assertTrue(queue.snapshot().isEmpty());
  }

  @Test public void reconnectAndDuplicateCompletionDoNotDuplicateOrRebind() {
    VoicePlaybackReceiptQueue queue = new VoicePlaybackReceiptQueue();
    VoicePlaybackTarget first = target("one", A, 0, 5);
    assertTrue(queue.retain(first));
    assertTrue(queue.retain(target("one", A, 0, 6)));
    assertFalse(queue.retain(target("two", A, 0, 6)));
    List<VoicePlaybackTarget> snapshot = queue.snapshot();
    assertEquals(1,snapshot.size());
    snapshot.clear();
    assertSame(first,queue.snapshot().get(0));
    assertTrue(queue.confirm("one", A, 0));
  }

  @Test public void boundedQueueNeverDiscardsOlderUnconfirmedReceipt() {
    VoicePlaybackReceiptQueue queue = new VoicePlaybackReceiptQueue(1);
    VoicePlaybackTarget first=target("old", A, 2, 5);
    assertTrue(queue.retain(first));
    assertTrue(queue.retain(first));
    assertFalse(queue.retain(target("new", B, 2, 6)));
    assertSame(first,queue.snapshot().get(0));
    assertTrue(queue.confirm("old", A, 2));
    assertTrue(queue.retain(target("new", B, 2, 6)));
  }

  @Test public void replayAndIncompleteIdentityAreNotCompletionProofs() {
    VoicePlaybackReceiptQueue queue = new VoicePlaybackReceiptQueue();
    assertFalse(queue.retain(new VoicePlaybackTarget("turn",A,0,5,false)));
    assertFalse(queue.retain(target("","",0,5)));
    assertFalse(queue.retain(null));
    assertTrue(queue.snapshot().isEmpty());
  }
}
