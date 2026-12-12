package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;

public class VoicePlaybackProgressTest {
  @Test public void resumeStartsAtPlayedNotQueuedBytes() {
    VoicePlaybackProgress p = new VoicePlaybackProgress(2);
    p.begin(0);
    p.written(3200,3200);
    p.observe(600);
    assertEquals(1200,p.playedPosition());
    assertFalse(p.drained(3200));
    p.begin(p.playedPosition());
    p.written(2000,2000);
    p.observe(1000);
    assertTrue(p.drained(3200));
    assertTrue(p.wholeStreamPlayed(3200));
    // Previous absolute-offset comparison rejects the new track's relative head.
    assertFalse(VoicePlaybackCompletionPolicy.allFramesPlayed(3200,1000,2));
  }
  @Test public void finalQueuedFramesMustDrainForReplayToo() {
    VoicePlaybackProgress p = new VoicePlaybackProgress(2);
    p.begin(0); p.written(640,640); p.observe(319);
    assertFalse(p.drained(640));
    p.observe(320);
    assertTrue(p.drained(640));
  }
  @Test public void forwardSeekCannotAcknowledgeSkippedPrefix() {
    VoicePlaybackProgress p = new VoicePlaybackProgress(2);
    p.begin(0); p.written(800,800); p.observe(200);
    p.begin(1000); p.written(600,600); p.observe(300);
    assertTrue(p.drained(1600));
    assertFalse(p.wholeStreamPlayed(1600));
    p.begin(400); p.written(1200,1200); p.observe(600);
    assertTrue(p.wholeStreamPlayed(1600));
  }
  @Test public void backwardSeekDoesNotEraseAlreadyConfirmedPrefix() {
    VoicePlaybackProgress p = new VoicePlaybackProgress(2);
    p.begin(0); p.written(1200,1200); p.observe(500);
    p.begin(200); p.written(1400,1400); p.observe(700);
    assertTrue(p.wholeStreamPlayed(1600));
  }
  @Test public void unaccountedAndImpossibleHeadDoNotProvePlayback() {
    VoicePlaybackProgress p = new VoicePlaybackProgress(2);
    p.begin(0); p.written(800,800); p.observe(200);
    p.observe(401); p.observe(-1);
    assertEquals(400,p.playedPosition());
    assertFalse(p.wholeStreamPlayed(800));
    p.observe(400); assertTrue(p.wholeStreamPlayed(800));
  }
  @Test public void decreasingHeadRequiresNewTrackBeforeMoreProof() {
    VoicePlaybackProgress p = new VoicePlaybackProgress(2);
    p.begin(0); p.written(800,800); p.observe(200);
    p.observe(100); p.observe(400);
    assertFalse(p.wholeStreamPlayed(800));
    p.begin(p.playedPosition()); p.written(400,400); p.observe(200);
    assertTrue(p.wholeStreamPlayed(800));
  }
  @Test public void replacementStreamCannotInheritOldProof() {
    VoicePlaybackProgress p = new VoicePlaybackProgress(2);
    p.begin(0); p.written(800,800); p.observe(400);
    assertTrue(p.wholeStreamPlayed(800));
    p.reset(); p.begin(400); p.written(400,400); p.observe(200);
    assertFalse(p.wholeStreamPlayed(800));
  }
  @Test public void partialWritesAccountOnlyReturnedAlignedBytes() {
    VoicePlaybackProgress p = new VoicePlaybackProgress(2);
    p.begin(0); p.written(200,800); p.observe(100);
    assertEquals(200,p.playedPosition());
    assertFalse(p.drained(800));
    p.written(600,600); p.observe(400);
    assertTrue(p.wholeStreamPlayed(800));
  }
  @Test(expected=IllegalStateException.class)
  public void oddWriteFailsClosed() {
    VoicePlaybackProgress p = new VoicePlaybackProgress(2);
    p.begin(0); p.written(3,4);
  }
  @Test(expected=IllegalStateException.class)
  public void oversizedWriteFailsClosed() {
    VoicePlaybackProgress p = new VoicePlaybackProgress(2);
    p.begin(0); p.written(6,4);
  }
}
