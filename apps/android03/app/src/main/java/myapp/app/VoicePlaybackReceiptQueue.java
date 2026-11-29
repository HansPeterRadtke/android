package myapp.app;

import java.util.ArrayList;
import java.util.List;

/** Completed device playback proofs are independent of the current player.
 * Retain exact immutable tuples across network reconnect, until a positive
 * matching server receipt. This bounded process-local queue is not proof
 * of remote persistence or app-process restart recovery.
 */
final class VoicePlaybackReceiptQueue {
  static final int DEFAULT_LIMIT = 128;
  private final int limit;
  private final List<VoicePlaybackTarget> pending = new ArrayList<>();

  VoicePlaybackReceiptQueue() { this(DEFAULT_LIMIT); }
  VoicePlaybackReceiptQueue(int limit) {
    if (limit < 1) throw new IllegalArgumentException("positive receipt limit required");
    this.limit = limit;
  }

  synchronized boolean retain(VoicePlaybackTarget target) {
    if (target == null || !target.liveAssistant || !target.hasRemoteIdentity()) return false;
    for (VoicePlaybackTarget item : pending) {
      if (item.matchesReceipt(target.turnId, target.streamId, target.generation)) return true;
      // A stream ID must never be rebound to another turn/generation.
      if (item.streamId.equals(target.streamId)) return false;
    }
    // Refuse overflow explicitly; never evict an unconfirmed proof to make
    // a later one appear successfully retained.
    if (pending.size() >= limit) return false;
    pending.add(target);
    return true;
  }

  synchronized boolean confirm(Object turn, Object stream, Object generation) {
    if (!(turn instanceof String) || !(stream instanceof String)
        || !(generation instanceof Integer)) return false;
    for (int i = 0; i < pending.size(); i++) {
      if (pending.get(i).matchesReceipt((String) turn, (String) stream, (Integer) generation)) {
        pending.remove(i);
        return true;
      }
    }
    return false;
  }

  synchronized List<VoicePlaybackTarget> snapshot() {
    return new ArrayList<>(pending);
  }
}
