package myapp.app;

/** No device-access policy for the return values of Android AudioTrack.write. */
final class VoicePlaybackWriteHealth {
  static final int MAX_EMPTY_WRITES = 30;
  private int consecutiveEmptyWrites;

  static String remoteControlForHardwareFailure(boolean liveAssistantAudio) {
    // `cancel` would interrupt SWAAG's model operation, which is not
    // authorized merely because Android's speaker disappeared.
    return liveAssistantAudio ? "stop_audio" : "";
  }

  int check(int written, boolean currentPlayback) {
    if (!currentPlayback) {
      consecutiveEmptyWrites = 0;
      return 0;
    }
    if (written < 0) {
      throw new IllegalStateException("Speaker output write failed with Android code " + written);
    }
    if (written == 0) {
      if (++consecutiveEmptyWrites >= MAX_EMPTY_WRITES) {
        throw new IllegalStateException("Speaker output stalled after repeated empty writes");
      }
    } else {
      consecutiveEmptyWrites = 0;
    }
    return written;
  }
}
