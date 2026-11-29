package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;

public class VoicePlaybackTargetTest {
  private static final String A="0123456789abcdef0123456789abcdef";
  private static final String B="abcdef0123456789abcdef0123456789";

  @Test public void protocolRequiresExactIntegerCapability() {
    assertTrue(VoicePlaybackTarget.supportsStopProtocol(1));
    for (Object v : new Object[]{null, "1", 1.0, true, 0, 2})
      assertFalse(VoicePlaybackTarget.supportsStopProtocol(v));
  }

  @Test public void stopRequiresExactNegotiatedCurrentConnectionAndCompleteIdentity() {
    VoicePlaybackTarget t = new VoicePlaybackTarget("turn", A, 0, 12, true);
    assertTrue(t.maySendStop(12,12));
    assertFalse(t.maySendStop(13,12));
    assertFalse(t.maySendStop(12,13));
    assertFalse(t.maySendStop(12,-1));
    for (VoicePlaybackTarget invalid : new VoicePlaybackTarget[]{
        new VoicePlaybackTarget("", A, 0, 12, true),
        new VoicePlaybackTarget("turn", "", 0, 12, true),
        new VoicePlaybackTarget("turn", "not-a-stream", 0, 12, true),
        new VoicePlaybackTarget("turn", A, -1, 12, true),
        new VoicePlaybackTarget("turn", A, 0, -1, true)})
      assertFalse(invalid.maySendStop(12,12));
  }

  @Test public void oldEndCannotCloseNewStreamEvenWhenAudioGenerationIsSame() {
    VoicePlaybackTarget t = new VoicePlaybackTarget("turn", B, 2, 14, true);
    assertTrue(t.matchesEnd(B,2,14,true));
    assertFalse(t.matchesEnd(A,2,14,true));
    assertFalse(t.matchesEnd(B,1,14,true));
    assertFalse(t.matchesEnd(B,2,13,true));
    assertFalse(t.matchesEnd("",2,14,true));
    assertTrue(t.matchesEnd("",2,14,false));
  }

  @Test public void stoppingHistoricalReplayCannotDiscardLivePlaybackReceipt() {
    VoicePlaybackTarget live = new VoicePlaybackTarget("turn", A, 3, 15, true);
    VoicePlaybackTarget replay = new VoicePlaybackTarget("turn", B, 3, 15, false);
    assertTrue(live.matchesReceipt("turn",A,3));
    assertFalse(live.matchesReceipt("turn",B,3));
    assertFalse(live.matchesReceipt("other",A,3));
    assertFalse(replay.matchesReceipt("turn",B,3));
    assertTrue(replay.maySendStop(15,15));
  }
}
