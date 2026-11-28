package myapp.app;

/**
 * Start streaming only after a short PCM reserve; never strand a short reply.
 * The first packet alone can be much shorter than the interval until the next
 * packet despite total synthesis being faster than realtime. This decision
 * has no authority to submit, replay or cancel a model operation.
 */
final class VoiceStreamingPlaybackPolicy {
  static final int MIN_START_BUFFER_MS = 500;
  private boolean pending;

  VoiceStreamingPlaybackPolicy(boolean autoPlay) { pending = autoPlay; }

  synchronized boolean shouldStart(int bufferedMs, boolean streamEnded) {
    if (!pending || bufferedMs <= 0) return false;
    if (!streamEnded && bufferedMs < MIN_START_BUFFER_MS) return false;
    pending = false;
    return true;
  }

  synchronized void suppressPendingAutoStart() { pending = false; }

  static boolean isCurrentStart(long expectedSerial, long actualSerial) {
    return expectedSerial == actualSerial;
  }
}
