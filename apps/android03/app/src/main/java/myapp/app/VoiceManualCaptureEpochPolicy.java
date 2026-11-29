package myapp.app;

/** Pure state guard for an interrupted explicit manual-recording replacement. */
final class VoiceManualCaptureEpochPolicy {
  private VoiceManualCaptureEpochPolicy() {}

  static boolean canReplaceOldRecording(boolean manualUploadInFlight) {
    return !manualUploadInFlight;
  }

  static boolean captureIsManual(boolean manualCapturePendingFinalization) {
    // Capture mode is fixed when Record starts; changing the settings checkbox
    // before the posted Stop/save callback cannot turn local PCM into uplink.
    return manualCapturePendingFinalization;
  }

  static boolean mayRestoreSavedAudio(boolean replacementPending) {
    return !replacementPending;
  }

  static boolean mayTranscribe(boolean recordingDurablyPublished,
                               boolean replacementPending) {
    return recordingDurablyPublished && !replacementPending;
  }
}
