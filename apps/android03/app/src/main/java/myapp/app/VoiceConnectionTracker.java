package myapp.app;

import java.util.function.LongPredicate;

final class VoiceConnectionTracker {
  private long generation;

  VoiceConnectionTracker() {
    // The conversation ID survives Activity/process restarts. A counter
    // beginning at one does not: a stale socket from the previous process
    // may still have a larger generation and reject the replacement.
    this(System.currentTimeMillis());
  }

  VoiceConnectionTracker(long initialGeneration) {
    generation = Math.max(0L, initialGeneration);
  }
  private boolean connectionAttempted = false;
  private int reconnectAttempt = 0;
  private boolean open = false;
  private boolean activeAttempt = false;
  private boolean mediaConfirmed = false;
  private boolean helloReady = false;
  private VoiceServiceHealth health = VoiceServiceHealth.unknown();
  private long healthAtMs = -1L;
  private long openedAtMs = 0L;
  private long lastHeartbeatMs = 0L;
  private long lastMediaAckMs = 0L;

  synchronized boolean restoreGenerationFloor(long persistedGeneration) {
    // Called once, after the Activity loads app-private durable state and
    // BEFORE its first network handshake. Never change an active socket ID.
    if (connectionAttempted) return false;
    generation = Math.max(generation, Math.max(0L, persistedGeneration));
    return true;
  }

  synchronized long beginConnectDurably(LongPredicate persist) {
    // A successful synchronous durable write must precede every WebSocket
    // handshake. If storage is unavailable, an older socket stays owned and
    // no new identity is exposed to the server or applied in memory.
    if (generation == Long.MAX_VALUE || persist == null) return -1L;
    long candidate = generation + 1L;
    try {
      if (!persist.test(candidate)) return -1L;
    } catch (RuntimeException inaccessibleStorage) {
      return -1L;
    }
    generation = candidate;
    connectionAttempted = true;
    open = false;
    activeAttempt = true;
    mediaConfirmed = false;
    helloReady = false;
    health = VoiceServiceHealth.unknown();
    healthAtMs = -1L;
    openedAtMs = 0L;
    lastHeartbeatMs = 0L;
    return generation;
  }

  synchronized long beginConnect() {
    // Retained for offline connection-state tests. Production must use the
    // durable variant so the counter survives process restart/clock changes.
    return beginConnectDurably(candidate -> true);
  }

  synchronized boolean owns(long candidateGeneration) {
    return candidateGeneration == generation;
  }

  synchronized boolean onOpen(long candidateGeneration, long nowMs) {
    if (!owns(candidateGeneration) || !activeAttempt || open) return false;
    open = true;
    mediaConfirmed = false;
    openedAtMs = nowMs;
    lastHeartbeatMs = nowMs;
    return true;
  }

  synchronized boolean isActiveAttempt(long candidateGeneration) {
    return owns(candidateGeneration) && activeAttempt;
  }

  synchronized boolean isOpenGeneration(long candidateGeneration) {
    return owns(candidateGeneration) && open && activeAttempt;
  }

  static boolean matchesGeneration(Object value, long expected) {
    return (value instanceof Integer || value instanceof Long)
        && ((Number)value).longValue()==expected;
  }

  synchronized boolean acceptHello(long candidateGeneration, Object reportedGeneration,
      Object reportedConversation, String expectedConversation, long observedAtMs,
      VoiceServiceHealth observed) {
    if (!isOpenGeneration(candidateGeneration) || helloReady
        || !matchesGeneration(reportedGeneration,candidateGeneration)
        || !(reportedConversation instanceof String)
        || expectedConversation==null || expectedConversation.isEmpty()
        || !expectedConversation.equals(reportedConversation)) return false;
    helloReady = true;
    healthAtMs = observedAtMs;
    health = observed==null ? VoiceServiceHealth.unknown() : observed;
    return true;
  }

  synchronized boolean hasHello(long candidateGeneration) {
    return isOpenGeneration(candidateGeneration) && helloReady;
  }

  synchronized boolean hasHello() {
    return hasHello(generation);
  }

  synchronized boolean acceptHealthHeartbeat(long candidateGeneration, long nowMs,
      long observedAtMs, VoiceServiceHealth observed) {
    if (!hasHello(candidateGeneration) || !onHeartbeat(candidateGeneration,nowMs)) return false;
    // A missing/malformed snapshot is not permission to preserve old readiness.
    healthAtMs = observedAtMs;
    health = observed==null ? VoiceServiceHealth.unknown() : observed;
    return true;
  }

  synchronized void markDependencyFailure(long candidateGeneration, String stage) {
    if (hasHello(candidateGeneration)) health = health.withFailure(stage);
  }

  synchronized VoiceServiceHealth currentHealth(long nowMs, long staleMs) {
    return hasHello() && healthAtMs >= 0L && nowMs >= healthAtMs
        && staleMs > 0L && nowMs-healthAtMs <= staleMs
        ? health : VoiceServiceHealth.unknown();
  }

  synchronized boolean shouldCloseAfterBackground(long backgroundGeneration, boolean connectionWanted) {
    return owns(backgroundGeneration) && !connectionWanted;
  }

  synchronized boolean onHeartbeat(long candidateGeneration, long nowMs) {
    if (!owns(candidateGeneration) || !open) return false;
    lastHeartbeatMs = nowMs;
    return true;
  }

  synchronized boolean onMediaAck(long candidateGeneration, long nowMs) {
    if (!owns(candidateGeneration) || !open) return false;
    lastMediaAckMs = nowMs;
    lastHeartbeatMs = nowMs;
    mediaConfirmed = true;
    reconnectAttempt = 0;
    return true;
  }

  synchronized boolean onClosed(long candidateGeneration) {
    if (!owns(candidateGeneration) || !activeAttempt) return false;
    activeAttempt = false;
    open = false;
    mediaConfirmed = false;
    helloReady = false;
    health = VoiceServiceHealth.unknown();
    healthAtMs = -1L;
    return true;
  }

  synchronized int nextReconnectAttempt(int maxExponent) {
    int attempt = reconnectAttempt;
    reconnectAttempt = Math.min(Math.max(0, maxExponent), reconnectAttempt + 1);
    return attempt;
  }

  synchronized boolean heartbeatStale(long nowMs, long staleMs) {
    return open && lastHeartbeatMs > 0L && nowMs - lastHeartbeatMs > staleMs;
  }

  synchronized boolean mediaPathStale(long nowMs, long staleMs) {
    if (!open || openedAtMs <= 0L) return false;
    long reference = mediaConfirmed && lastMediaAckMs > 0L ? lastMediaAckMs : openedAtMs;
    return nowMs - reference > staleMs;
  }

  synchronized boolean isOpen() { return open; }
  synchronized boolean isMediaConfirmed() { return mediaConfirmed; }
  synchronized long currentGeneration() { return generation; }
  synchronized long lastMediaAckMs() { return lastMediaAckMs; }
}
