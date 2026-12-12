package myapp.app;

/** Track-relative playback-head evidence for one immutable PCM stream.
 * All calls are serialized by the owning player's lock.
 * A seek/recreated track starts a new coordinate system, not a new stream.
 */
final class VoicePlaybackProgress {
  private final int frameBytes;
  private int trackStart;
  private int queued;
  private int played;
  private int contiguous;
  private boolean headDiscontinuous;

  VoicePlaybackProgress(int frameBytes) {
    if (frameBytes <= 0) throw new IllegalArgumentException("Invalid PCM frame size");
    this.frameBytes = frameBytes;
  }

  void reset() {
    trackStart = queued = played = contiguous = 0;
    headDiscontinuous = false;
  }

  void begin(int offset) {
    if (offset < 0 || offset % frameBytes != 0)
      throw new IllegalArgumentException("Invalid playback offset");
    trackStart = queued = played = offset;
    headDiscontinuous = false;
  }

  void written(int count, int requested) {
    if (count < 0 || count > requested || count % frameBytes != 0
        || count > Integer.MAX_VALUE - queued)
      throw new IllegalStateException("Invalid PCM write count");
    queued += count;
  }

  void observe(int rawHead) {
    if (headDiscontinuous) return;
    long absolute = trackStart + Integer.toUnsignedLong(rawHead) * frameBytes;
    // A concurrent write may not yet be accounted for. Do not interpret
    // an out-of-range head as proof of delivery.
    if (absolute > queued) return;
    if (absolute < played) {
      // A bounded track cannot wrap. A reset invalidates its remaining proof.
      headDiscontinuous = true;
      return;
    }
    played = (int) absolute;
    if (trackStart <= contiguous) contiguous = Math.max(contiguous, played);
  }

  int playedPosition() { return played; }

  boolean drained(int totalBytes) {
    return !headDiscontinuous && totalBytes > 0 && totalBytes % frameBytes == 0
        && queued == totalBytes && played == totalBytes;
  }

  boolean wholeStreamPlayed(int totalBytes) {
    return drained(totalBytes) && contiguous == totalBytes;
  }
}
