package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;

public class VoicePlaybackWriteHealthTest {
  @Test public void failedSpeakerStopsOnlyLiveAudioNotAgentWorkOrManualReplay() {
    assertEquals("stop_audio", VoicePlaybackWriteHealth.remoteControlForHardwareFailure(true));
    assertEquals("", VoicePlaybackWriteHealth.remoteControlForHardwareFailure(false));
    assertNotEquals("cancel", VoicePlaybackWriteHealth.remoteControlForHardwareFailure(true));
  }
  @Test public void deadAudioOutputDoesNotBecomeSilence() {
    VoicePlaybackWriteHealth guard = new VoicePlaybackWriteHealth();
    assertEquals(640, guard.check(640, true));
    try {guard.check(-6,true);fail("Dead AudioTrack was ignored");}
    catch (IllegalStateException e) {assertTrue(e.getMessage().contains("-6"));}
  }

  @Test public void allNegativeWriteErrorsFailClosed() {
    for (int code : new int[]{-1,-2,-3,-4,-5,-6}) {
      try {new VoicePlaybackWriteHealth().check(code,true);fail("Error " + code + " ignored");}
      catch (IllegalStateException expected) {assertTrue(expected.getMessage().contains(String.valueOf(code)));}
    }
  }

  @Test public void repeatedZeroWritesAreBounded() {
    VoicePlaybackWriteHealth guard = new VoicePlaybackWriteHealth();
    for (int i=1;i<VoicePlaybackWriteHealth.MAX_EMPTY_WRITES;i++)
      assertEquals(0,guard.check(0,true));
    try {guard.check(0,true);fail("Audio output could spin without advancing a frame");}
    catch(IllegalStateException expected){assertTrue(expected.getMessage().contains("stalled"));}
  }

  @Test public void successfulPartialWriteResetsZeroStreak() {
    VoicePlaybackWriteHealth guard = new VoicePlaybackWriteHealth();
    for(int i=0;i<VoicePlaybackWriteHealth.MAX_EMPTY_WRITES-1;i++)guard.check(0,true);
    assertEquals(64,guard.check(64,true));
    for(int i=0;i<VoicePlaybackWriteHealth.MAX_EMPTY_WRITES-1;i++)guard.check(0,true);
    assertEquals(80,guard.check(80,true));
  }

  @Test public void cancellationDuringBlockingWriteIsNotAnOutputError() {
    VoicePlaybackWriteHealth guard=new VoicePlaybackWriteHealth();
    assertEquals(0,guard.check(-6,false));
    for(int i=0;i<VoicePlaybackWriteHealth.MAX_EMPTY_WRITES-1;i++)guard.check(0,true);
    assertEquals(0,guard.check(0,false));
    assertEquals(0,guard.check(0,true));
  }
}
