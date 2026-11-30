package myapp.app;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

/** Stable, content-bound identity for an explicitly recorded manual PCM utterance.
 *
 * The caller must durably commit a new identity before any WebSocket frames
 * are emitted, and reuse the identical pair after a lost acknowledgement.
 * Never derive an identity only from speech audio: a new recording containing
 * identical words is still a new user intent and must receive a new ID.
 */
final class VoiceManualUploadIdentity {
  final String id;
  final String pcmSha256;
  final boolean newlyCreated;

  private VoiceManualUploadIdentity(String id, String pcmSha256, boolean newlyCreated) {
    this.id = id;
    this.pcmSha256 = pcmSha256;
    this.newlyCreated = newlyCreated;
  }

  static boolean validId(String value) {
    return value != null && value.matches("[0-9a-f]{32}");
  }

  static boolean validSha256(String value) {
    return value != null && value.matches("[0-9a-f]{64}");
  }

  static String sha256(byte[] pcm) {
    if (pcm == null || pcm.length == 0) throw new IllegalArgumentException("empty manual recording");
    final byte[] digest;
    try {
      digest = MessageDigest.getInstance("SHA-256").digest(pcm);
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException("SHA-256 unavailable", impossible);
    }
    final char[] hex = new char[digest.length * 2];
    for (int i = 0; i < digest.length; i++) {
      int b = digest[i] & 0xff;
      hex[i * 2] = Character.forDigit((b >>> 4) & 0xf, 16);
      hex[i * 2 + 1] = Character.forDigit(b & 0xf, 16);
    }
    return new String(hex);
  }

  static final int PROTOCOL = 1;
  static final int COMPLETION_PROTOCOL = 1;
  static final int RECOVERY_PROTOCOL = 1;

  /** Explicit protocol only. A shared release string, boolean or string "1"
   * is not evidence that the connected receiver supports durable retries. */
  static boolean supportsProtocol(Object value) {
    return value instanceof Integer && ((Integer) value) == PROTOCOL;
  }

  static boolean supportsWholeRecordingProtocol(Object upload, Object completion) {
    return supportsProtocol(upload)
        && completion instanceof Integer && ((Integer)completion) == COMPLETION_PROTOCOL;
  }

  // Only a current full-recording proof may acknowledge retained manual PCM.
  // Matching ID/hash alone was also present on older partial-chunk receipts.
  static boolean matchesWholeRecordingFinal(String storedId, String storedSha,
      String returnedId, String returnedSha, boolean manualRelevant,
      Object complete, Object turnId) {
    return matchesServerFinalIdentity(storedId,storedSha,returnedId,returnedSha,manualRelevant)
        && (!manualRelevant || (Boolean.TRUE.equals(complete)
            && turnId instanceof String && !((String)turnId).trim().isEmpty()));
  }

  static boolean supportsRecoveryProtocol(Object value) {
    return value instanceof Integer && ((Integer)value) == RECOVERY_PROTOCOL;
  }

  /** A server review condition is not consent to perform recovery. */
  static final class RecoveryOffer {
    final long generation;
    final String id, sha, turn;
    private RecoveryOffer(long generation, String id, String sha, String turn) {
      this.generation=generation; this.id=id; this.sha=sha; this.turn=turn;
    }
    static RecoveryOffer from(long generation, String storedId, String storedSha,
        String returnedId, String returnedSha, Object turn, boolean capability) {
      if (!capability || generation<0 || !(turn instanceof String)
          || !((String)turn).matches("[A-Za-z0-9_-]{1,128}")
          || !matchesServerFinalIdentity(storedId,storedSha,returnedId,returnedSha,true)) return null;
      return new RecoveryOffer(generation,storedId,storedSha,(String)turn);
    }
    boolean matches(long currentGeneration, String currentId, String currentSha) {
      return generation==currentGeneration && id.equals(currentId) && sha.equals(currentSha);
    }
    boolean mayConfirm(RecoveryOffer current, long currentGeneration, String currentId,
        String currentSha, boolean ready, boolean idle, boolean unedited) {
      return this==current && matches(currentGeneration,currentId,currentSha)
          && ready && idle && unedited;
    }
    boolean matchesRecording(VoiceManualUploadIdentity identity) {
      return identity!=null && !identity.newlyCreated && id.equals(identity.id)
          && sha.equals(identity.pcmSha256);
    }
  }

  static boolean wholeRecordingFailure(String message) {
    return "manual_transcription_incomplete".equals(message)
        || "manual_recording_storage_unavailable".equals(message)
        || "manual_upload_completion_unverified".equals(message);
  }

  static boolean mayUpload(long currentGeneration, long helloGeneration,
      long readyGeneration, boolean connectionOpen) {
    return connectionOpen && currentGeneration >= 0
        && currentGeneration == helloGeneration && currentGeneration == readyGeneration;
  }

  static boolean matchesServerFinalIdentity(String storedId, String storedSha,
      String returnedId, String returnedSha, boolean currentManualRecordingRelevant) {
    boolean unbound = (returnedId == null || returnedId.isEmpty())
        && (returnedSha == null || returnedSha.isEmpty());
    if (!currentManualRecordingRelevant) return unbound;
    return validId(storedId) && validSha256(storedSha)
        && storedId.equals(returnedId) && storedSha.equals(returnedSha);
  }

  // A broken acknowledgement for this upload is a review condition;
  // an unrelated old ID is simply stale and must not cancel our retry.
  static boolean rejectedFinalRequiresReview(String storedId, String returnedId) {
    return returnedId == null || returnedId.isEmpty()
        || (validId(storedId) && storedId.equals(returnedId));
  }

  static boolean mayClearAcknowledgedRecording(String acknowledgedTurn,
      String submittedTurn, String acknowledgedId, String currentId,
      boolean recordingAvailable, boolean captureOrUploadInFlight) {
    return recordingAvailable && !captureOrUploadInFlight
        && acknowledgedTurn != null && !acknowledgedTurn.isEmpty()
        && acknowledgedTurn.equals(submittedTurn)
        && validId(acknowledgedId) && acknowledgedId.equals(currentId);
  }

  static VoiceManualUploadIdentity resolve(String storedId, String storedSha256, byte[] pcm) {
    String digest = sha256(pcm);
    String id = storedId == null ? "" : storedId;
    String previousHash = storedSha256 == null ? "" : storedSha256;
    if (id.isEmpty() && previousHash.isEmpty()) {
      // A new explicit recording, not a duplicate of an older same-audio turn.
      String created = UUID.randomUUID().toString().replace("-", "");
      if (!validId(created)) throw new IllegalStateException("Invalid random upload identity");
      return new VoiceManualUploadIdentity(created, digest, true);
    }
    if (!validId(id) || !validSha256(previousHash) || !previousHash.equals(digest)) {
      // An uncertain earlier operation must never acquire a *different* ID and
      // silently replay an external effect; keep the saved audio for review.
      throw new IllegalArgumentException("Saved manual upload identity does not match retained audio");
    }
    return new VoiceManualUploadIdentity(id, digest, false);
  }
}
