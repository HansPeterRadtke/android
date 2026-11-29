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
  private static final class Store implements VoicePlaybackReceiptQueue.Store {
    String data;
    boolean failWrite;
    int writes;
    public String read() { return data; }
    public void write(String snapshot) throws java.io.IOException {
      if (failWrite) throw new java.io.IOException("fixture disk failure");
      data=snapshot; writes++;
    }
  }

  @Test public void durableJournalReopensAndRetiresOnlyExactAuthoritativeDisposition() {
    Store store=new Store();
    VoicePlaybackReceiptQueue first=new VoicePlaybackReceiptQueue(128,store);
    assertTrue(first.retain(target("one",A,2,5)));
    assertTrue(first.retain(target("two",B,3,5)));
    assertEquals(2,store.writes);
    VoicePlaybackReceiptQueue reopened=new VoicePlaybackReceiptQueue(128,store);
    assertTrue(reopened.isAvailable());
    assertEquals(2,reopened.snapshot().size());
    assertFalse(reopened.reconcile("one",A,2,"unknown"));
    assertFalse(reopened.reconcile("one",A,2,"untransmitted"));
    assertFalse(reopened.reconcile("one",A,3,"superseded"));
    assertEquals(2,store.writes);
    assertTrue(reopened.reconcile("one",A,2,"confirmed"));
    assertTrue(reopened.reconcile("two",B,3,"superseded"));
    assertTrue(new VoicePlaybackReceiptQueue(128,store).snapshot().isEmpty());
    assertEquals(4,store.writes);
  }

  @Test public void corruptJournalRemainsUntouchedAndCannotAuthoriseEmptySync() {
    for(String raw:new String[]{"","voice-receipts-v1\ntruncated",
        "voice-receipts-v1\none\t"+A+"\t02\t5\n",
        "voice-receipts-v1\none\t"+A+"\t2\t5\ntwo\t"+A+"\t3\t5\n"}) {
      Store store=new Store();store.data=raw;
      VoicePlaybackReceiptQueue queue=new VoicePlaybackReceiptQueue(128,store);
      assertFalse(queue.isAvailable());
      assertFalse(queue.retain(target("one",A,2,5)));
      assertEquals(raw,store.data);
      assertEquals(0,store.writes);
    }
  }

  @Test public void failedWriteDoesNotClaimDurabilityOrEraseAnOlderProof() {
    Store store=new Store();
    VoicePlaybackReceiptQueue queue=new VoicePlaybackReceiptQueue(128,store);
    assertTrue(queue.retain(target("one",A,2,5)));
    String retained=store.data;
    store.failWrite=true;
    assertFalse(queue.confirm("one",A,2));
    assertFalse(queue.isAvailable());
    assertFalse(queue.retain(target("two",B,3,5)));
    assertEquals(retained,store.data);
    assertEquals(1,queue.snapshot().size());
    store.failWrite=false;
    VoicePlaybackReceiptQueue reopened=new VoicePlaybackReceiptQueue(128,store);
    assertTrue(reopened.isAvailable());
    assertTrue(reopened.confirm("one",A,2));
    assertTrue(reopened.snapshot().isEmpty());
  }

  @Test public void firstReceiptWriteFailureNeverBecomesAnAcceptedProof() {
    Store store=new Store();store.failWrite=true;
    VoicePlaybackReceiptQueue queue=new VoicePlaybackReceiptQueue(128,store);
    assertFalse(queue.retain(target("one",A,2,5)));
    assertFalse(queue.isAvailable());
    assertTrue(queue.snapshot().isEmpty());
    assertNull(store.data);
  }

}
