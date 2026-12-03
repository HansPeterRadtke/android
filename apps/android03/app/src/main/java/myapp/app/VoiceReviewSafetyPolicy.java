package myapp.app;

/** Server-determined review reasons never grant automatic command authority. */
final class VoiceReviewSafetyPolicy {
  private VoiceReviewSafetyPolicy() {}

  static boolean isUnverifiedSpeakerReason(String reason) {
    return "speaker_identity_unverified".equals(reason);
  }

  static boolean isUnavailableClassifierReason(String reason) {
    return "turn_classifier_unavailable".equals(reason);
  }

  static boolean isIncompleteRecognitionReason(String reason) {
    return "speech_recognition_incomplete".equals(reason);
  }

  static boolean isIncompleteRecognition(Object value) {
    return Boolean.TRUE.equals(value);
  }

  static boolean isRestoredDraftReason(String reason) {
    return "restored_draft".equals(reason);
  }

  static boolean isRestorableDraft(String status, int index, int count) {
    return "draft".equals(status) && count > 0 && index >= 0 && index == count - 1;
  }

  static boolean isUnsubmittedReviewDraft(String status, boolean requiresReview) {
    return "draft".equals(status) && requiresReview;
  }
  /** Prefer the current unsent recording when history provides its replay identity. */
  static String reviewAudioTurn(String draftTurn, boolean hasDraftAudio, String lastUserAudioTurn) {
    if (hasDraftAudio && draftTurn != null && !draftTurn.isEmpty()) return draftTurn;
    return lastUserAudioTurn == null ? "" : lastUserAudioTurn;
  }
}
