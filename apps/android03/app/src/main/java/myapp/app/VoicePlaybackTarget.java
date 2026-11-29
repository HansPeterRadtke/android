package myapp.app;

/** Immutable identity captured by the player before a Stop or output callback. */
final class VoicePlaybackTarget {
  static final int STOP_PROTOCOL = 1;
  final String turnId;
  final String streamId;
  final int generation;
  final long connectionGeneration;
  final boolean liveAssistant;

  VoicePlaybackTarget(String turnId, String streamId, int generation,
      long connectionGeneration, boolean liveAssistant) {
    this.turnId = turnId == null ? "" : turnId;
    this.streamId = streamId == null ? "" : streamId;
    this.generation = generation;
    this.connectionGeneration = connectionGeneration;
    this.liveAssistant = liveAssistant;
  }

  static boolean supportsStopProtocol(Object value) {
    return value instanceof Integer && ((Integer) value) == STOP_PROTOCOL;
  }

  boolean hasRemoteIdentity() {
    return !turnId.isEmpty() && streamId.matches("[a-f0-9]{32}")
        && generation >= 0 && connectionGeneration >= 0;
  }

  boolean maySendStop(long currentConnection, long negotiatedConnection) {
    return hasRemoteIdentity() && connectionGeneration == currentConnection
        && connectionGeneration == negotiatedConnection;
  }

  boolean matchesReceipt(String turn, String stream, int outputGeneration) {
    return liveAssistant && hasRemoteIdentity()
        && VoicePlaybackReceiptPolicy.matches(turnId, streamId, generation,
            turn, stream, outputGeneration);
  }

  boolean matchesEnd(String stream, int outputGeneration, long connection,
      boolean strict) {
    if (connection != connectionGeneration) return false;
    if (generation >= 0 && generation != outputGeneration) return false;
    if (stream != null && !stream.isEmpty()) return stream.equals(streamId);
    return !strict;
  }
}
