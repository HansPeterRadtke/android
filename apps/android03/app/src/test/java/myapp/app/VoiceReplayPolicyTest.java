package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.concurrent.atomic.AtomicInteger;

public class VoiceReplayPolicyTest {
  private long verified(VoiceConnectionTracker tracker) {
    long gen = tracker.beginConnect();
    assertTrue(tracker.onOpen(gen, 1));
    assertTrue(tracker.acceptHello(gen, gen, "test", "test", 1, VoiceServiceHealth.unknown()));
    return gen;
  }

  @Test public void openWithoutVerifiedHelloNeverEnqueues() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker(10);
    long gen = tracker.beginConnect();
    assertTrue(tracker.onOpen(gen, 1));
    assertEquals(VoiceReplayPolicy.Result.NOT_CONNECTED,
        VoiceReplayPolicy.send(tracker, gen, () -> true, () -> { fail(); return true; }));
  }

  @Test public void staleGenerationAndReplacedSocketNeverEnqueue() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker(10);
    long old = verified(tracker), next = verified(tracker);
    assertEquals(VoiceReplayPolicy.Result.NOT_CONNECTED,
        VoiceReplayPolicy.send(tracker, old, () -> true, () -> { fail(); return true; }));
    assertEquals(VoiceReplayPolicy.Result.NOT_CONNECTED,
        VoiceReplayPolicy.send(tracker, next, () -> false, () -> { fail(); return true; }));
  }

  @Test public void rejectedTransportDoesNotReportQueuedOrRetry() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker(10);
    long gen = verified(tracker);
    AtomicInteger calls = new AtomicInteger();
    assertEquals(VoiceReplayPolicy.Result.REJECTED,
        VoiceReplayPolicy.send(tracker, gen, () -> true, () -> {
          calls.incrementAndGet(); return false;
        }));
    assertEquals(1, calls.get());
    assertTrue(tracker.hasHello(gen));
  }

  @Test public void acceptedEnqueueIsExactlyOnceAndDoesNotMutateConnection() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker(10);
    long gen = verified(tracker);
    AtomicInteger calls = new AtomicInteger();
    assertEquals(VoiceReplayPolicy.Result.QUEUED,
        VoiceReplayPolicy.send(tracker, gen, () -> true, () -> {
          assertTrue(Thread.holdsLock(tracker));
          calls.incrementAndGet(); return true;
        }));
    assertEquals(1, calls.get());
    assertTrue(tracker.hasHello(gen));
  }

  @Test public void closedSocketCannotEnqueue() {
    VoiceConnectionTracker tracker = new VoiceConnectionTracker(10);
    long gen = verified(tracker);
    assertTrue(tracker.onClosed(gen));
    assertEquals(VoiceReplayPolicy.Result.NOT_CONNECTED,
        VoiceReplayPolicy.send(tracker, gen, () -> true, () -> { fail(); return true; }));
  }

  @Test public void playbackOnlyRefusalsHaveSpecificNonGlobalNotices() {
    assertEquals(R.string.replay_already_playing, VoiceReplayPolicy.errorNotice("replay_in_progress"));
    assertEquals(R.string.replay_reply_in_progress, VoiceReplayPolicy.errorNotice("reply_in_progress"));
    assertEquals(R.string.replay_audio_unavailable, VoiceReplayPolicy.errorNotice("turn_not_found"));
    assertEquals(R.string.replay_audio_unavailable, VoiceReplayPolicy.errorNotice("audio_not_available"));
    assertEquals(R.string.replay_request_failed, VoiceReplayPolicy.errorNotice("unknown"));
    assertEquals(R.string.replay_request_failed, VoiceReplayPolicy.errorNotice(null));
  }
}
