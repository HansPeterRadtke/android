package myapp.app;

/**
 * Detect unrecoverable Android AudioRecord input failures without accepting
 * an error code as ordinary silence, and without retrying a dead mic forever.
 * This policy is independent of microphone permissions, route choice, voice
 * recognition, and any authority to submit a speech turn.
 */
final class VoiceCaptureReadHealth {
  // AudioRecord.READ_BLOCKING should ordinarily return positive PCM samples.
  // Persistent zero-length reads are abnormal; let a few transient zeros pass
  // and sleep in the capture loop rather than burning a CPU core.
  static final int MAX_EMPTY_READS = 30;
  private int consecutiveEmptyReads;

  int check(int count, boolean recordingActive) {
    if (!recordingActive) {
      consecutiveEmptyReads = 0;
      return 0; // An intentional stop must not become a microphone error.
    }
    if (count < 0) {
      throw new IllegalStateException("Microphone audio read failed with Android code " + count);
    }
    if (count == 0) {
      if (++consecutiveEmptyReads >= MAX_EMPTY_READS) {
        throw new IllegalStateException("Microphone audio input stalled after repeated empty reads");
      }
    } else {
      consecutiveEmptyReads = 0;
    }
    return count;
  }
}
