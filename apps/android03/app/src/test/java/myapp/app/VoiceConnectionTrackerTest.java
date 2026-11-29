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
  @Test public void lateOpenCannotReviveClosedOrUnstartedGeneration() {
    VoiceConnectionTracker t=new VoiceConnectionTracker(10L);
    assertFalse(t.onOpen(10,100));
    long g=t.beginConnect();
    assertTrue(t.onClosed(g));
    assertFalse(t.onOpen(g,200));
    assertFalse(t.isOpen());
    assertFalse(t.isActiveAttempt(g));
    long fresh=t.beginConnect();
    assertTrue(t.onOpen(fresh,300));
    assertFalse(t.onOpen(fresh,400));
  }

  @Test public void helloRequiresExactIntegerAndConversationAndCannotBeReplayed() {
    VoiceConnectionTracker t=new VoiceConnectionTracker(10L);
    long g=t.beginConnect();
    VoiceServiceHealth health=VoiceServiceHealth.from(VoiceServiceHealthTest.components(true,true)::get);
    assertFalse(t.acceptHello(g,g,"c","c",100,health));
    assertTrue(t.onOpen(g,100));
    for (Object wrong:new Object[]{String.valueOf(g),(double)g,true,g-1,null})
      assertFalse(t.acceptHello(g,wrong,"c","c",100,health));
    assertFalse(t.acceptHello(g,g,"another","c",100,health));
    assertFalse(t.hasHello());
    assertTrue(t.acceptHello(g,(int)g,"c","c",100,health));
    assertTrue(t.hasHello(g));
    assertFalse(t.acceptHello(g,g,"c","c",101,VoiceServiceHealth.unknown()));
    assertEquals(VoiceServiceHealth.Notice.DEPENDENCIES_READY,t.currentHealth(102,100).notice());
  }

  @Test public void staleHeartbeatAndErrorCannotOverwriteReplacementHealth() {
    VoiceConnectionTracker t=new VoiceConnectionTracker(10);
    long old=t.beginConnect();t.onOpen(old,10);
    VoiceServiceHealth good=VoiceServiceHealth.from(VoiceServiceHealthTest.components(true,true)::get);
    VoiceServiceHealth manual=VoiceServiceHealth.from(VoiceServiceHealthTest.components(true,false)::get);
    assertFalse(t.acceptHealthHeartbeat(old,11,11,good));
    assertTrue(t.acceptHello(old,old,"c","c",12,good));
    assertTrue(t.onClosed(old));
    long fresh=t.beginConnect();t.onOpen(fresh,20);
    assertTrue(t.acceptHello(fresh,fresh,"c","c",20,manual));
    assertFalse(t.acceptHealthHeartbeat(old,21,21,good));
    t.markDependencyFailure(old,"stt");
    assertEquals(VoiceServiceHealth.Notice.MANUAL_REVIEW_CLASSIFIER_UNAVAILABLE,
                 t.currentHealth(22,100).notice());
    assertTrue(t.acceptHealthHeartbeat(fresh,23,23,null));
    assertEquals(VoiceServiceHealth.Notice.CHECKING,t.currentHealth(24,100).notice());
    assertTrue(t.onClosed(fresh));
    assertFalse(t.hasHello());
    assertFalse(t.acceptHealthHeartbeat(fresh,25,25,good));
  }

  @Test public void microphoneAcknowledgementsDoNotRefreshDependencyEvidence() {
    VoiceConnectionTracker t=new VoiceConnectionTracker(10);
    long g=t.beginConnect();t.onOpen(g,100);
    VoiceServiceHealth good=VoiceServiceHealth.from(VoiceServiceHealthTest.components(true,true)::get);
    assertTrue(t.acceptHello(g,g,"c","c",100,good));
    assertTrue(t.onMediaAck(g,10000));
    assertEquals(VoiceServiceHealth.Notice.DEPENDENCIES_READY,t.currentHealth(200,100).notice());
    assertEquals(VoiceServiceHealth.Notice.CHECKING,t.currentHealth(201,100).notice());
    assertEquals(VoiceServiceHealth.Notice.CHECKING,t.currentHealth(99,100).notice());
    assertTrue(t.acceptHealthHeartbeat(g,10001,202,good));
    assertEquals(VoiceServiceHealth.Notice.DEPENDENCIES_READY,t.currentHealth(203,100).notice());
  }

  @Test public void delayedBackgroundCloseCannotCloseResumedOrReplacementSocket() {
    VoiceConnectionTracker t=new VoiceConnectionTracker(10);
    long old=t.beginConnect();t.onOpen(old,100);
    assertTrue(t.shouldCloseAfterBackground(old,false));
    assertFalse(t.shouldCloseAfterBackground(old,true));
    long fresh=t.beginConnect();t.onOpen(fresh,200);
    assertFalse(t.shouldCloseAfterBackground(old,false));
    assertTrue(t.shouldCloseAfterBackground(fresh,false));
  }

}
