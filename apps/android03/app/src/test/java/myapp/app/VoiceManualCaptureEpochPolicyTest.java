package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;

public final class VoiceManualCaptureEpochPolicyTest {
  @Test public void previouslySavedManualRecordingWithNoNewCaptureCanRestore() {
    assertTrue(VoiceManualCaptureEpochPolicy.mayRestoreSavedAudio(false));
    assertTrue(VoiceManualCaptureEpochPolicy.mayTranscribe(true,false));
  }
  @Test public void crashedReplacementMustNotRestoreOldPcmAsNewRequest() {
    assertFalse(VoiceManualCaptureEpochPolicy.mayRestoreSavedAudio(true));
    assertFalse(VoiceManualCaptureEpochPolicy.mayTranscribe(true,true));
  }
  @Test public void failureToPublishNewRecordingCannotAuthorizeTranscription() {
    assertFalse(VoiceManualCaptureEpochPolicy.mayTranscribe(false,true));
    assertFalse(VoiceManualCaptureEpochPolicy.mayTranscribe(false,false));
  }
  @Test public void persistedNewRecordingRequiresCommittedMarkerClear() {
    assertFalse(VoiceManualCaptureEpochPolicy.mayTranscribe(true,true));
    assertTrue(VoiceManualCaptureEpochPolicy.mayTranscribe(true,false));
  }
  @Test public void manualCaptureModeRemainsPinnedThroughDelayedUiFinalization() {
    assertTrue(VoiceManualCaptureEpochPolicy.captureIsManual(true));
    assertFalse(VoiceManualCaptureEpochPolicy.captureIsManual(false));
  }

  @Test public void anotherCaptureCannotDiscardAnActiveUploader() {
    assertFalse(VoiceManualCaptureEpochPolicy.canReplaceOldRecording(true));
    assertTrue(VoiceManualCaptureEpochPolicy.canReplaceOldRecording(false));
  }
}
