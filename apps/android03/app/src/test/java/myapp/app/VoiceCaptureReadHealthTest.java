package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;

public final class VoiceCaptureReadHealthTest {
  @Test public void deadMicrophoneErrorMustNotBeMistakenForSilence() {
    VoiceCaptureReadHealth guard = new VoiceCaptureReadHealth();
    assertEquals(512, guard.check(512, true));
    try {
      guard.check(-6, true); // Android AudioRecord.ERROR_DEAD_OBJECT.
      fail("A disconnected microphone must stop capture, not spin indefinitely");
    } catch (IllegalStateException expected) {
      assertTrue(expected.getMessage().contains("-6"));
    }
  }

  @Test public void anyOtherNegativeAudioRecordErrorAlsoStopsCapture() {
    for (int code : new int[]{-1, -2, -3, -4, -5}) {
      VoiceCaptureReadHealth guard = new VoiceCaptureReadHealth();
      try {
        guard.check(code, true);
        fail("Negative microphone read was accepted: " + code);
      } catch (IllegalStateException expected) {
        assertTrue(expected.getMessage().contains(String.valueOf(code)));
      }
    }
  }

  @Test public void persistentZeroReadsMustNotSpinForever() {
    VoiceCaptureReadHealth guard = new VoiceCaptureReadHealth();
    for (int i = 1; i < VoiceCaptureReadHealth.MAX_EMPTY_READS; i++) {
      assertEquals(0, guard.check(0, true));
    }
    try {
      guard.check(0, true);
      fail("Capture was permitted to spin forever on repeated empty reads");
    } catch (IllegalStateException expected) {
      assertTrue(expected.getMessage().contains("stalled"));
    }
  }

  @Test public void realAudioResetsTheEmptyReadCounter() {
    VoiceCaptureReadHealth guard = new VoiceCaptureReadHealth();
    for (int i = 0; i < VoiceCaptureReadHealth.MAX_EMPTY_READS - 1; i++)
      guard.check(0, true);
    assertEquals(960, guard.check(960, true));
    for (int i = 0; i < VoiceCaptureReadHealth.MAX_EMPTY_READS - 1; i++)
      guard.check(0, true);
    assertEquals(480, guard.check(480, true));
  }

  @Test public void deliberateStopIsNotAMicrophoneFailure() {
    VoiceCaptureReadHealth guard = new VoiceCaptureReadHealth();
    assertEquals(0, guard.check(-6, false));
    for (int i = 0; i < VoiceCaptureReadHealth.MAX_EMPTY_READS - 1; i++)
      guard.check(0, true);
    assertEquals(0, guard.check(0, false));
    assertEquals(0, guard.check(0, true));
  }
}
