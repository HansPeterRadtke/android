package myapp.app;

import java.util.function.BooleanSupplier;

/** Historical media requests never grant conversational or capture authority. */
final class VoiceReplayPolicy {
  enum Result { QUEUED, NOT_CONNECTED, REJECTED }
  private VoiceReplayPolicy() {}

  static Result send(VoiceConnectionTracker tracker, long generation,
      BooleanSupplier sameSocket, BooleanSupplier enqueue) {
    // Keep ownership, verified hello and the one enqueue in the same fence.
    // The operation is never replayed automatically on a replacement socket.
    synchronized (tracker) {
      if (!tracker.hasHello(generation) || !sameSocket.getAsBoolean())
        return Result.NOT_CONNECTED;
      return enqueue.getAsBoolean() ? Result.QUEUED : Result.REJECTED;
    }
  }

  static int errorNotice(String message) {
    if ("replay_in_progress".equals(message)) return R.string.replay_already_playing;
    if ("reply_in_progress".equals(message)) return R.string.replay_reply_in_progress;
    if ("audio_not_available".equals(message) || "turn_not_found".equals(message))
      return R.string.replay_audio_unavailable;
    return R.string.replay_request_failed;
  }
}
