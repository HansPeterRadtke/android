package myapp.app;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Bounded journal of exact playback proofs, independent of active media. */
final class VoicePlaybackReceiptQueue {
  static final int DEFAULT_LIMIT = 128;
  static final int MAX_JOURNAL_CHARS = 65536;
  interface Store {
    String read() throws IOException;
    void write(String snapshot) throws IOException;
  }

  private final int limit;
  private final Store store;
  private final List<VoicePlaybackTarget> pending = new ArrayList<>();
  private boolean available = true;

  VoicePlaybackReceiptQueue() { this(DEFAULT_LIMIT, null); }
  VoicePlaybackReceiptQueue(int limit) { this(limit, null); }
  VoicePlaybackReceiptQueue(int limit, Store store) {
    if (limit < 1 || limit > DEFAULT_LIMIT) throw new IllegalArgumentException("invalid receipt limit");
    this.limit = limit;
    this.store = store;
    if (store != null) {
      try {
        pending.addAll(decode(store.read(), limit));
      } catch (IOException | RuntimeException failure) {
        // Preserve the unreadable journal. Never turn corruption into an
        // apparently empty set that authorizes automatic replay.
        available = false;
      }
    }
  }

  synchronized boolean isAvailable() { return available; }

  private static boolean valid(VoicePlaybackTarget t) {
    return t != null && t.liveAssistant && t.hasRemoteIdentity()
        && t.turnId.matches("[A-Za-z0-9_-]{1,256}");
  }

  private static boolean containsStream(List<VoicePlaybackTarget> items, String stream) {
    for (VoicePlaybackTarget t : items) if (t.streamId.equals(stream)) return true;
    return false;
  }

  static String encode(List<VoicePlaybackTarget> items) throws IOException {
    if (items.size() > DEFAULT_LIMIT) throw new IOException("receipt journal exceeds limit");
    StringBuilder result = new StringBuilder("voice-receipts-v1\n");
    List<VoicePlaybackTarget> seen = new ArrayList<>();
    for (VoicePlaybackTarget t : items) {
      if (!valid(t) || containsStream(seen, t.streamId)) throw new IOException("invalid receipt identity");
      seen.add(t);
      result.append(t.turnId).append('\t').append(t.streamId).append('\t')
          .append(t.generation).append('\t').append(t.connectionGeneration).append('\n');
    }
    if (result.length() > MAX_JOURNAL_CHARS) throw new IOException("receipt journal exceeds size");
    return result.toString();
  }

  static List<VoicePlaybackTarget> decode(String raw, int limit) throws IOException {
    List<VoicePlaybackTarget> items = new ArrayList<>();
    if (raw == null) return items; // only the store may attest no journal exists
    if (raw.length() > MAX_JOURNAL_CHARS || !raw.startsWith("voice-receipts-v1\n")
        || !raw.endsWith("\n")) throw new IOException("invalid receipt journal");
    String[] lines = raw.split("\n", -1);
    if (lines.length - 2 > limit) throw new IOException("receipt journal exceeds count");
    for (int i=1; i<lines.length-1; i++) {
      String[] f = lines[i].split("\t", -1);
      if (f.length != 4) throw new IOException("invalid receipt record");
      try {
        int generation = Integer.parseInt(f[2]);
        long connection = Long.parseLong(f[3]);
        VoicePlaybackTarget t = new VoicePlaybackTarget(f[0], f[1], generation, connection, true);
        if (!Integer.toString(generation).equals(f[2]) || !Long.toString(connection).equals(f[3])
            || !valid(t) || containsStream(items, t.streamId)) throw new IOException("invalid receipt tuple");
        items.add(t);
      } catch (NumberFormatException failure) {
        throw new IOException("invalid receipt number", failure);
      }
    }
    return items;
  }

  private boolean replace(List<VoicePlaybackTarget> candidate) {
    if (!available) return false;
    try {
      if (store != null) store.write(encode(candidate));
    } catch (IOException | RuntimeException failure) {
      // A failed write can be ambiguous. Freeze this in-memory view rather
      // than overwrite unknown persisted bytes or claim receipt durability.
      available = false;
      return false;
    }
    pending.clear();
    pending.addAll(candidate);
    return true;
  }

  synchronized boolean retain(VoicePlaybackTarget target) {
    if (!available || !valid(target)) return false;
    for (VoicePlaybackTarget item : pending) {
      if (item.matchesReceipt(target.turnId, target.streamId, target.generation)) return true;
      if (item.streamId.equals(target.streamId)) return false;
    }
    if (pending.size() >= limit) return false;
    List<VoicePlaybackTarget> candidate = new ArrayList<>(pending);
    candidate.add(target);
    return replace(candidate);
  }

  synchronized boolean confirm(Object turn, Object stream, Object generation) {
    if (!available || !(turn instanceof String) || !(stream instanceof String)
        || !(generation instanceof Integer)) return false;
    for (int i=0; i<pending.size(); i++) {
      if (pending.get(i).matchesReceipt((String)turn,(String)stream,(Integer)generation)) {
        List<VoicePlaybackTarget> candidate = new ArrayList<>(pending);
        candidate.remove(i);
        return replace(candidate);
      }
    }
    return false;
  }

  synchronized boolean reconcile(Object turn, Object stream, Object generation, Object status) {
    // Terminal rejection is not positive confirmation, but the server has
    // proved that this exact old stream cannot become its current proof.
    if (!"confirmed".equals(status) && !"superseded".equals(status) && !"stopped".equals(status))
      return false;
    return confirm(turn, stream, generation);
  }

  synchronized List<VoicePlaybackTarget> snapshot() { return new ArrayList<>(pending); }
}
