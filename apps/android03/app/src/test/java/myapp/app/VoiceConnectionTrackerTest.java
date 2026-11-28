package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;

public class VoiceConnectionTrackerTest {
  @Test public void clockRollbackUsesDurableGenerationFromPreviousProcess() {
    final long[] persisted = {0L};
    VoiceConnectionTracker previous = new VoiceConnectionTracker(200_000L);
    long first = previous.beginConnectDurably(next -> { persisted[0] = next; return true; });
    long second = previous.beginConnectDurably(next -> { persisted[0] = next; return true; });
    assertTrue(second > first);
    VoiceConnectionTracker restartedWithEarlierClock = new VoiceConnectionTracker(100_000L);
    restartedWithEarlierClock.restoreGenerationFloor(persisted[0]);
    long latest = restartedWithEarlierClock.beginConnectDurably(next -> {
      persisted[0] = next;
      return true;
    });
    assertTrue("clock rollback must not reject the restarted client's new socket", latest > second);
    assertEquals(latest, persisted[0]);
  }

  @Test public void failedPersistentWriteNeverClaimsNewSocketGeneration() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker(30L);
    long first = tracker.beginConnectDurably(next -> true);
    assertTrue(tracker.onOpen(first, 1000));
    assertEquals(-1L, tracker.beginConnectDurably(next -> false));
    assertEquals(first, tracker.currentGeneration());
    assertTrue("a failed write must not break the existing socket", tracker.isOpen());
    assertEquals(-1L, tracker.beginConnectDurably(next -> {
      throw new IllegalStateException("simulated persistent storage failure");
    }));
    assertTrue(tracker.isOpen());
    assertTrue(tracker.beginConnectDurably(next -> true) > first);
  }

  @Test public void corruptStoredFloorCannotReduceCurrentGeneration() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker(9000L);
    tracker.restoreGenerationFloor(-123L);
    tracker.restoreGenerationFloor(10L);
    assertTrue(tracker.restoreGenerationFloor(99000L));
    assertEquals(99001L, tracker.beginConnectDurably(next -> true));
    assertFalse("restoring after the first connection must not change ownership",
        tracker.restoreGenerationFloor(999999L));
    assertEquals(99001L, tracker.currentGeneration());
  }

  @Test public void exhaustedGenerationIsRefusedBeforePersistOrOverflow() {
    final int[] writeAttempts = {0};
    VoiceConnectionTracker tracker = new VoiceConnectionTracker(Long.MAX_VALUE);
    assertEquals(-1L, tracker.beginConnectDurably(next -> { writeAttempts[0]++; return true; }));
    assertEquals(0, writeAttempts[0]);
    assertEquals(Long.MAX_VALUE, tracker.currentGeneration());
  }

  @Test public void newProcessDoesNotResetConnectionCounterToOne() {
    long before = System.currentTimeMillis();
    VoiceConnectionTracker tracker = new VoiceConnectionTracker();
    assertTrue("first connection must be based on a process-independent epoch",
        tracker.beginConnect() >= before);
  }

  @Test public void newProcessCanSupersedeEarlierClockGeneration() {
    VoiceConnectionTracker firstProcess = new VoiceConnectionTracker(100000L);
    long previous = firstProcess.beginConnect();
    previous = firstProcess.beginConnect();
    VoiceConnectionTracker restartedProcess = new VoiceConnectionTracker(100100L);
    long current = restartedProcess.beginConnect();
    assertTrue("restarted client needs a higher generation to replace its own old socket",
        current > previous);
  }

  @Test public void oldOrInvalidClockSeedIsClampedBeforeConnect() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker(-8L);
    assertEquals(1L, tracker.beginConnect());
  }

  @Test public void staleGenerationCannotMutateCurrentConnection() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker();
    long oldGeneration = tracker.beginConnect();
    assertTrue(tracker.onOpen(oldGeneration, 1000));
    long currentGeneration = tracker.beginConnect();
    assertFalse(tracker.onClosed(oldGeneration));
    assertFalse(tracker.onMediaAck(oldGeneration, 2000));
    assertTrue(tracker.onOpen(currentGeneration, 2100));
    assertTrue(tracker.isOpen());
    assertFalse(tracker.isMediaConfirmed());
  }

  @Test public void closeIsHandledOnlyOncePerGeneration() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker();
    long generation = tracker.beginConnect();
    tracker.onOpen(generation, 1000);
    assertTrue(tracker.onClosed(generation));
    assertFalse(tracker.onClosed(generation));
  }

  @Test public void mediaAckIsTheOnlyHealthyBackoffReset() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker();
    assertEquals(0, tracker.nextReconnectAttempt(6));
    assertEquals(1, tracker.nextReconnectAttempt(6));
    long generation = tracker.beginConnect();
    assertTrue(tracker.onOpen(generation, 1000));
    assertEquals(2, tracker.nextReconnectAttempt(6));
    assertTrue(tracker.onMediaAck(generation, 1100));
    assertEquals(0, tracker.nextReconnectAttempt(6));
  }

  @Test public void mediaPathHasGraceAndThenBecomesStale() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker();
    long generation = tracker.beginConnect();
    tracker.onOpen(generation, 1000);
    assertFalse(tracker.mediaPathStale(10999, 10000));
    assertTrue(tracker.mediaPathStale(11001, 10000));
    tracker.onMediaAck(generation, 12000);
    assertFalse(tracker.mediaPathStale(21999, 10000));
    assertTrue(tracker.mediaPathStale(22001, 10000));
  }

  @Test public void lastSuccessfulMediaAckSurvivesReconnectForFreshness() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker();
    long first = tracker.beginConnect();
    tracker.onOpen(first, 1000);
    tracker.onMediaAck(first, 1200);
    tracker.onClosed(first);
    long second = tracker.beginConnect();
    tracker.onOpen(second, 2000);
    assertEquals(1200L, tracker.lastMediaAckMs());
    assertFalse(tracker.mediaPathStale(11999, 10000));
    assertTrue(tracker.mediaPathStale(12001, 10000));
  }

  @Test public void reconnectAttemptSaturates() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker();
    for (int i = 0; i < 20; i++) tracker.nextReconnectAttempt(3);
    assertEquals(3, tracker.nextReconnectAttempt(3));
  }
}
