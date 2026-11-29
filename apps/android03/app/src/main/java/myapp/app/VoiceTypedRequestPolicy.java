package myapp.app;

/** Identity matching for idempotent typed-turn retry and delayed server ACKs. */
final class VoiceTypedRequestPolicy {
  private VoiceTypedRequestPolicy() {}

  static boolean isValidId(String requestId) {
    return requestId != null && requestId.matches("[0-9a-f]{32}");
  }

  static boolean mayRetry(String pendingId, String priorText, String currentDraft) {
    return isValidId(pendingId) && priorText != null && currentDraft != null
        && priorText.equals(currentDraft.trim());
  }

  /** A reconnect can retry only the same explicitly authorized typed request. */
  static boolean mayRetryAfterReconnect(String speechTurnId, String pendingId,
      String priorText, String currentDraft) {
    return speechTurnId != null && speechTurnId.isEmpty()
        && priorText != null && !priorText.trim().isEmpty()
        && mayRetry(pendingId, priorText, currentDraft);
  }

  static boolean matchesAck(String pendingId, String pendingText, String serverTurn,
      String serverText) {
    return isValidId(pendingId) && serverTurn != null
        && serverTurn.equals("turn-client-" + pendingId)
        && pendingText != null && pendingText.equals(serverText);
  }
}
