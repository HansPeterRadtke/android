package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;

/** Source-backed offline checks, no device credentials or agent requests. */
public class VoiceReviewSafetyPolicyTest {
  @Test public void exactServerReasonsRemainManualReview() {
    assertTrue(VoiceReviewSafetyPolicy.isUnverifiedSpeakerReason("speaker_identity_unverified"));
    assertTrue(VoiceReviewSafetyPolicy.isUnavailableClassifierReason("turn_classifier_unavailable"));
    for (String reason : new String[] {null, "", "manual_mode", "asr_verification_degraded",
        "speaker_identity_unverified_extra", "turn_classifier_unavailable_extra"}) {
      assertFalse(VoiceReviewSafetyPolicy.isUnverifiedSpeakerReason(reason));
      assertFalse(VoiceReviewSafetyPolicy.isUnavailableClassifierReason(reason));
    }
  }

  @Test public void incompleteRecognitionUsesExactBooleanAndReason() {
    assertTrue(VoiceReviewSafetyPolicy.isIncompleteRecognition(Boolean.TRUE));
    for (Object value : new Object[] {null,Boolean.FALSE,1,"true","false"}) {
      assertFalse(VoiceReviewSafetyPolicy.isIncompleteRecognition(value));
    }
    assertTrue(VoiceReviewSafetyPolicy.isIncompleteRecognitionReason("speech_recognition_incomplete"));
    assertFalse(VoiceReviewSafetyPolicy.isIncompleteRecognitionReason("empty_final"));
    assertFalse(VoiceReviewSafetyPolicy.isIncompleteRecognitionReason("speech_recognition_incomplete_extra"));
    assertFalse(VoiceReviewSafetyPolicy.isIncompleteRecognitionReason(null));
  }

  @Test public void incompleteCaptureIsReviewableAcrossLiveAndRestoredPaths() throws Exception {
    String source=activitySource();
    String ws=method(source,"private void handleWsJson(");
    String history=method(source,"private void replaceConversationHistory(");
    assertTrue(ws.contains("isIncompleteRecognitionReason(reason)"));
    assertTrue(ws.contains("isIncompleteRecognition(obj.opt(\"asr_incomplete\"))"));
    assertTrue(ws.contains("if (incomplete || !autoSend || restored)"));
    assertTrue(ws.contains("speechDraftVisible = !heard.isEmpty() || !pendingTurnId.isEmpty()"));
    assertTrue(ws.contains("latestUserTurnId = pendingTurnId"));
    assertTrue(ws.contains("voice_incomplete_recognition_review_required"));
    assertTrue(history.contains("isIncompleteRecognition(turn.opt(\"asr_incomplete\"))"));
    assertTrue(history.contains("finalDraftIncomplete"));
    assertTrue(history.contains("voice_incomplete_recognition_review_required"));
    assertTrue(history.contains("VoiceReviewSafetyPolicy.reviewAudioTurn"));
    assertFalse(history.contains("submitDraft("));
    assertFalse(ws.contains("submitDraft("));
  }

  @Test public void restoredDraftEventsAndLatestIntentAreDistinguished() {
    assertTrue(VoiceReviewSafetyPolicy.isRestoredDraftReason("restored_draft"));
    assertFalse(VoiceReviewSafetyPolicy.isRestoredDraftReason("manual_mode"));
    assertFalse(VoiceReviewSafetyPolicy.isRestoredDraftReason(null));
    assertTrue(VoiceReviewSafetyPolicy.isRestorableDraft("draft", 0, 1));
    assertTrue(VoiceReviewSafetyPolicy.isRestorableDraft("draft", 4, 5));
    assertFalse(VoiceReviewSafetyPolicy.isRestorableDraft("draft", 0, 2));
    assertFalse(VoiceReviewSafetyPolicy.isRestorableDraft("completed", 1, 2));
    assertFalse(VoiceReviewSafetyPolicy.isRestorableDraft("draft", -1, 0));
  }

  @Test public void onlyUnsubmittedServerDraftCanCarryReviewFlag() {
    assertTrue(VoiceReviewSafetyPolicy.isUnsubmittedReviewDraft("draft", true));
    assertFalse(VoiceReviewSafetyPolicy.isUnsubmittedReviewDraft("draft", false));
    assertFalse(VoiceReviewSafetyPolicy.isUnsubmittedReviewDraft("completed", true));
    assertFalse(VoiceReviewSafetyPolicy.isUnsubmittedReviewDraft(null, true));
  }

  @Test public void restoredUnsentRecordingKeepsItsReplayIdentity() {
    assertEquals("draft-a", VoiceReviewSafetyPolicy.reviewAudioTurn("draft-a", true, "older-a"));
    assertEquals("older-a", VoiceReviewSafetyPolicy.reviewAudioTurn("draft-a", false, "older-a"));
    assertEquals("older-a", VoiceReviewSafetyPolicy.reviewAudioTurn("", true, "older-a"));
    assertEquals("", VoiceReviewSafetyPolicy.reviewAudioTurn(null, false, null));
  }

  private static String activitySource() throws Exception {
    // The same tests run in Android03 AND the separate Voice Agent app,
    // which compiles the shared Android03 Activity from its source set.
    Path root = Paths.get("").toAbsolutePath();
    while (root != null) {
      Path source = root.resolve("apps/android03/app/src/main/java/myapp/app/MainActivity.java");
      if (Files.isRegularFile(source)) {
        return new String(Files.readAllBytes(source), StandardCharsets.UTF_8);
      }
      root = root.getParent();
    }
    throw new AssertionError("Canonical shared Activity source not found");
  }

  private static String method(String source, String name) {
    int start = source.indexOf(name);
    assertTrue("Missing " + name, start >= 0);
    int end = source.indexOf("\n  private ", start + name.length());
    assertTrue(end > start);
    return source.substring(start, end);
  }

  @Test public void reconnectHistoryIsReadOnlyAndGenerationFenced() throws Exception {
    String history = method(activitySource(), "private void replaceConversationHistory(");
    assertFalse(history.contains("submitDraft("));
    assertFalse(history.contains("sendAuthorizedDraft("));
    assertTrue(history.contains("connectionTracker.owns(listenerGeneration)"));
    assertTrue(history.contains("VoiceReviewSafetyPolicy.isUnsubmittedReviewDraft"));
    assertTrue(history.contains("VoiceReviewSafetyPolicy.reviewAudioTurn"));
    assertTrue(history.contains("VoiceReviewSafetyPolicy.isRestorableDraft"));
    assertTrue(history.contains("voice_restored_review_required"));
  }

  @Test public void neitherMediaAckNorSettingsMayInvokeSend() throws Exception {
    String code = activitySource();
    // The only invocation of the explicit Send path is its UI click listener.
    assertEquals(2, code.split("submitDraft\\(\\)", -1).length - 1);
    String ws = method(code, "private void handleWsJson(");
    assertTrue(ws.contains("voice_speaker_review_required"));
    assertTrue(ws.contains("voice_classifier_review_required"));
    assertTrue(ws.contains("VoiceReviewSafetyPolicy.isRestoredDraftReason"));
    assertTrue(ws.contains("obj.optBoolean(\"restored\", false)"));
    // The verified hello moved into a dedicated method. Require the only
    // reconnect retry to remain behind the exact authenticated handshake
    // and current-generation UI check, never a media ACK or health event.
    assertTrue(ws.contains("acceptServerHello(obj, listenerGeneration)"));
    assertFalse(ws.contains("retryPersistedTypedDraft()"));
    assertFalse(ws.contains("sendAuthorizedDraft("));
    assertFalse(ws.contains("submitDraft("));
    String hello = method(code, "private void acceptServerHello(");
    int accepted = hello.indexOf("connectionTracker.acceptHello(");
    int current = hello.indexOf("connectionTracker.hasHello(listenerGeneration)");
    int retry = hello.indexOf("if (typedSendPending) retryPersistedTypedDraft()");
    assertTrue(accepted >= 0 && current > accepted && retry > current);
    assertEquals(2, code.split(java.util.regex.Pattern.quote("retryPersistedTypedDraft()"), -1).length - 1);
    assertFalse(hello.contains("persistTypedIdentity("));
    assertFalse(hello.contains("sendAuthorizedDraft("));
    assertFalse(hello.contains("submitDraft("));
  }

  @Test public void reviewDetailsAreVisibleAndRetryCannotAllocateNewIdentity() throws Exception {
    String code = activitySource();
    String status = method(code, "private void setPrimaryStatus(");
    assertTrue(status.contains("foregroundMode == ForegroundMode.REVIEW"));
    String retry = method(code, "private void retryPersistedTypedDraft(");
    assertTrue(retry.contains("VoiceTypedRequestPolicy.mayRetryAfterReconnect"));
    assertTrue(retry.contains("sendAuthorizedDraft(socket, authorizedText, \"\", id)"));
    assertFalse(retry.contains("persistTypedIdentity("));
    assertFalse(retry.contains("UUID.randomUUID"));
    assertFalse(retry.contains("submitDraft("));
    String explicit = method(code, "private void submitDraft(");
    assertTrue(explicit.indexOf("persistTypedIdentity(value)") <
        explicit.indexOf("if (socket == null"));
  }
  @Test public void wholeRecordingReviewRequiresProofAndNeverSends() throws Exception {
    String code=activitySource();
    String hello=method(code,"private void acceptServerHello(");
    String ws=method(code,"private void handleWsJson(");
    String history=method(code,"private void replaceConversationHistory(");
    String upload=method(code,"private void transcribeManualRecording(");
    assertTrue(hello.contains("supportsWholeRecordingProtocol("));
    assertTrue(ws.contains("supportsWholeRecordingProtocol("));
    assertTrue(ws.contains("matchesWholeRecordingFinal("));
    assertTrue(history.contains("matchesWholeRecordingFinal("));
    assertTrue(upload.contains("VoiceManualUploadIdentity.COMPLETION_PROTOCOL"));
    int start=ws.indexOf("VoiceManualUploadIdentity.wholeRecordingFailure(message)");
    int end=ws.indexOf("manual_upload_id_conflict",start);
    assertTrue(start>=0 && end>start);
    String failure=ws.substring(start,end);
    assertTrue(failure.contains("matchesServerFinalIdentity("));
    assertTrue(failure.contains("manualTranscribePending = false"));
    assertTrue(failure.contains("ForegroundMode.REVIEW"));
    assertFalse(failure.contains("sendAuthorizedDraft("));
    assertFalse(failure.contains("submitDraft("));
    assertFalse(failure.contains("clearManualRecording("));
    assertFalse(failure.contains("durableManualUploadIdentity("));
  }

  @Test public void legacyRecoveryOnlyArmedByExplicitConfirmation() throws Exception {
    String code=activitySource();
    assertEquals(1,code.split(java.util.regex.Pattern.quote("manualRecoveryAuthorized = offer"),-1).length-1);
    String click=method(code,"private void onExplicitTranscribeClick(");
    assertTrue(click.contains("setPositiveButton(R.string.voice_manual_recovery_button"));
    assertTrue(click.contains("mayConfirmManualRecovery(offer)"));
    assertTrue(click.indexOf("setPositiveButton(")<click.indexOf("manualRecoveryAuthorized = offer"));
    String upload=method(code,"private void transcribeManualRecording(");
    assertTrue(upload.contains("manualRecoveryOffer != null && recovery != manualRecoveryOffer"));
    assertTrue(upload.contains("recovery.matchesRecording(identity)"));
    assertTrue(upload.contains("manual_recover_unverified_turn_id"));
    assertFalse(upload.contains("submitDraft("));
    assertFalse(click.contains("submitDraft("));
  }

  @Test public void recoveryNeverOverwritesUserEditOrAcceptsWrongOrigin() throws Exception {
    String code=activitySource();
    int edit=code.indexOf("if (!updatingDraftFromServer && manualRecoveryOffer != null)");
    int ordinary=code.indexOf("VoiceDraftClaimPolicy.shouldClaim(",edit);
    assertTrue(edit>=0 && ordinary>edit);
    String protect=code.substring(edit,ordinary);
    assertTrue(protect.contains("userClaimedDraft = true"));
    assertTrue(protect.indexOf("userClaimedDraft = true")<protect.indexOf("clearManualRecoveryConsent()"));
    assertTrue(protect.contains("sendControl(\"draft_claim\""));
    String ws=method(code,"private void handleWsJson(");
    assertTrue(ws.contains("recovery.turn.equals(obj.opt(\"manual_recovery_origin_turn_id\"))"));
    String history=method(code,"private void replaceConversationHistory(");
    assertTrue(history.contains("manualRecoveryAuthorized.turn.equals(turn.opt(\"manual_recovery_origin_turn_id\"))"));
    assertTrue(history.contains("!priorSpeechTurn.equals(finalDraftRecoveryOrigin)"));
  }

}
