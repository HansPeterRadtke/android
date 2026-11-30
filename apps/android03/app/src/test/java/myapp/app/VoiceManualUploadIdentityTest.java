package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;
import java.nio.charset.StandardCharsets;

public final class VoiceManualUploadIdentityTest {
  private static final byte[] ORIGINAL="one public recording".getBytes(StandardCharsets.UTF_8);
  private static final byte[] CHANGED="another public recording".getBytes(StandardCharsets.UTF_8);
  private static final String SAMPLE_ID="0123456789abcdef0123456789abcdef";

  @Test public void newRecordingGetsRandomCanonicalIdentityAndBoundHash() {
    VoiceManualUploadIdentity first=VoiceManualUploadIdentity.resolve("","",ORIGINAL);
    VoiceManualUploadIdentity second=VoiceManualUploadIdentity.resolve("","",ORIGINAL);
    assertTrue(first.newlyCreated);
    assertTrue(VoiceManualUploadIdentity.validId(first.id));
    assertTrue(VoiceManualUploadIdentity.validSha256(first.pcmSha256));
    assertEquals(VoiceManualUploadIdentity.sha256(ORIGINAL),first.pcmSha256);
    assertNotEquals(first.id,second.id);
    assertEquals(first.pcmSha256,second.pcmSha256);
  }

  @Test public void persistedIdentityIsExactAcrossAppAndSocketRecreation() {
    String sha=VoiceManualUploadIdentity.sha256(ORIGINAL);
    VoiceManualUploadIdentity same=VoiceManualUploadIdentity.resolve(SAMPLE_ID,sha,ORIGINAL);
    assertFalse(same.newlyCreated);
    assertEquals(SAMPLE_ID,same.id);
    assertEquals(sha,same.pcmSha256);
  }

  @Test public void changedRecordingCannotSilentlyCreateNewUploadIdentity() {
    String old=VoiceManualUploadIdentity.sha256(ORIGINAL);
    try {
      VoiceManualUploadIdentity.resolve(SAMPLE_ID,old,CHANGED);
      fail("Changed audio cannot replay a previous upload identity");
    } catch (IllegalArgumentException expected) { }
  }

  @Test public void malformedPartialOrUppercaseIdentityFailsClosed() {
    String sha=VoiceManualUploadIdentity.sha256(ORIGINAL);
    for (String[] values:new String[][] {
        {SAMPLE_ID,""},{"",sha},{"bad",sha},{SAMPLE_ID,"bad"},
        {SAMPLE_ID.toUpperCase(),sha},{SAMPLE_ID,sha.toUpperCase()}}) {
      try {
        VoiceManualUploadIdentity.resolve(values[0],values[1],ORIGINAL);
        fail("Untrusted previous upload metadata must fail closed");
      } catch (IllegalArgumentException expected) { }
    }
  }

  @Test public void contentDigestIsRawPcmByteSensitive() {
    byte[] modified=ORIGINAL.clone();modified[0] ^= 0x01;
    assertNotEquals(VoiceManualUploadIdentity.sha256(ORIGINAL),VoiceManualUploadIdentity.sha256(modified));
  }

  @Test public void emptyOrNullRecordingCannotBeSent() {
    for (byte[] data:new byte[][] { null, new byte[0] }) {
      try { VoiceManualUploadIdentity.resolve("","",data); fail("Empty PCM is not speech"); }
      catch (IllegalArgumentException expected) { }
    }
  }

  @Test public void onlyExplicitMatchingSocketCapabilityAllowsUpload() {
    assertTrue(VoiceManualUploadIdentity.supportsProtocol(1));
    for (Object v : new Object[]{null, "1", 1.0, true, 0, 2})
      assertFalse(VoiceManualUploadIdentity.supportsProtocol(v));
    assertTrue(VoiceManualUploadIdentity.mayUpload(17,17,17,true));
    assertFalse(VoiceManualUploadIdentity.mayUpload(17,17,-1,true));
    assertFalse(VoiceManualUploadIdentity.mayUpload(18,17,17,true));
    assertFalse(VoiceManualUploadIdentity.mayUpload(17,17,17,false));
    assertFalse(VoiceManualUploadIdentity.mayUpload(-1,-1,-1,true));
  }

  @Test public void manualFinalRequiresBothExactIdAndHash() {
    String sha=VoiceManualUploadIdentity.sha256(ORIGINAL);
    String wrong=VoiceManualUploadIdentity.sha256(CHANGED);
    assertTrue(VoiceManualUploadIdentity.matchesServerFinalIdentity(SAMPLE_ID,sha,SAMPLE_ID,sha,true));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalIdentity(SAMPLE_ID,sha,SAMPLE_ID,wrong,true));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalIdentity(SAMPLE_ID,sha,SAMPLE_ID,"",true));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalIdentity(SAMPLE_ID,sha,"","",true));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalIdentity(SAMPLE_ID,sha,null,null,true));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalIdentity(SAMPLE_ID,sha,
        "fedcba9876543210fedcba9876543210",sha,true));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalIdentity("",sha,SAMPLE_ID,sha,true));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalIdentity("", "", "", "", true));
  }

  @Test public void brokenCurrentAcknowledgementStopsRetryButUnrelatedStaleIdDoesNot() {
    assertTrue(VoiceManualUploadIdentity.rejectedFinalRequiresReview(SAMPLE_ID, ""));
    assertTrue(VoiceManualUploadIdentity.rejectedFinalRequiresReview(SAMPLE_ID, null));
    assertTrue(VoiceManualUploadIdentity.rejectedFinalRequiresReview(SAMPLE_ID, SAMPLE_ID));
    assertFalse(VoiceManualUploadIdentity.rejectedFinalRequiresReview(SAMPLE_ID,
        "fedcba9876543210fedcba9876543210"));
  }

  @Test public void staleManualAsrCannotReplaceLiveDraftAfterCaptureCleared() {
    String sha=VoiceManualUploadIdentity.sha256(ORIGINAL);
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalIdentity(SAMPLE_ID,sha,SAMPLE_ID,sha,false));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalIdentity("", "", SAMPLE_ID,sha,false));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalIdentity("", "", "",sha,false));
    assertTrue(VoiceManualUploadIdentity.matchesServerFinalIdentity("", "", "", "", false));
    assertTrue(VoiceManualUploadIdentity.matchesServerFinalIdentity("", "", null,null,false));
  }

  @Test public void onlyMatchingSubmissionCanClearTheAcknowledgedRecording() {
    assertTrue(VoiceManualUploadIdentity.mayClearAcknowledgedRecording(
        "turn-old","turn-old",SAMPLE_ID,SAMPLE_ID,true,false));
    assertFalse(VoiceManualUploadIdentity.mayClearAcknowledgedRecording(
        "turn-old","typed-other",SAMPLE_ID,SAMPLE_ID,true,false));
    assertFalse(VoiceManualUploadIdentity.mayClearAcknowledgedRecording(
        "turn-old","turn-old",SAMPLE_ID,"",true,false));
    assertFalse(VoiceManualUploadIdentity.mayClearAcknowledgedRecording(
        "turn-old","turn-old",SAMPLE_ID,SAMPLE_ID,true,true));
    assertFalse(VoiceManualUploadIdentity.mayClearAcknowledgedRecording(
        "turn-old","turn-old",SAMPLE_ID,SAMPLE_ID,false,false));
  }

  @Test public void exactSha256VectorAndCanonicalFormat() {
    assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
        VoiceManualUploadIdentity.sha256("hello".getBytes(StandardCharsets.UTF_8)));
    assertFalse(VoiceManualUploadIdentity.validId(null));
    assertFalse(VoiceManualUploadIdentity.validId(""));
    assertFalse(VoiceManualUploadIdentity.validSha256("a"));
  }
  @Test public void wholeRecordingCapabilityRequiresBothExactIntegerProtocols() {
    assertTrue(VoiceManualUploadIdentity.supportsWholeRecordingProtocol(1,1));
    for (Object bad:new Object[]{null,"1",1.0,true,0,2}) {
      assertFalse(VoiceManualUploadIdentity.supportsWholeRecordingProtocol(1,bad));
      assertFalse(VoiceManualUploadIdentity.supportsWholeRecordingProtocol(bad,1));
    }
  }

  @Test public void oldPartialReceiptCannotAcknowledgeMatchingRecording() {
    String sha=VoiceManualUploadIdentity.sha256(ORIGINAL);
    assertTrue(VoiceManualUploadIdentity.matchesServerFinalIdentity(SAMPLE_ID,sha,SAMPLE_ID,sha,true));
    for (Object bad:new Object[]{null,false,"true",1}) {
      assertFalse(VoiceManualUploadIdentity.matchesWholeRecordingFinal(
          SAMPLE_ID,sha,SAMPLE_ID,sha,true,bad,"turn-current"));
    }
    assertTrue(VoiceManualUploadIdentity.matchesWholeRecordingFinal(
        SAMPLE_ID,sha,SAMPLE_ID,sha,true,true,"turn-current"));
    assertFalse(VoiceManualUploadIdentity.matchesWholeRecordingFinal(
        SAMPLE_ID,sha,SAMPLE_ID,sha,true,true,""));
    assertFalse(VoiceManualUploadIdentity.matchesWholeRecordingFinal(
        SAMPLE_ID,sha,SAMPLE_ID,sha,true,true,123));
    assertFalse(VoiceManualUploadIdentity.matchesWholeRecordingFinal(
        SAMPLE_ID,sha,SAMPLE_ID,VoiceManualUploadIdentity.sha256(CHANGED),true,true,"turn-current"));
    assertTrue(VoiceManualUploadIdentity.matchesWholeRecordingFinal(
        "","","","",false,null,"live-speech"));
  }

  @Test public void incompleteWholeRecordingErrorsAreExplicitReviewConditions() {
    for (String error:new String[]{"manual_transcription_incomplete",
        "manual_recording_storage_unavailable","manual_upload_completion_unverified"})
      assertTrue(VoiceManualUploadIdentity.wholeRecordingFailure(error));
    for (String error:new String[]{null,"","manual_upload_id_conflict",
        "manual_transcription_incomplete_extra"})
      assertFalse(VoiceManualUploadIdentity.wholeRecordingFailure(error));
  }

  @Test public void explicitRecoveryOfferRequiresExactIdentityAndCurrentCapability() {
    String sha=VoiceManualUploadIdentity.sha256(ORIGINAL);
    assertTrue(VoiceManualUploadIdentity.supportsRecoveryProtocol(1));
    for (Object bad:new Object[]{null,true,"1",1.0,0,2})
      assertFalse(VoiceManualUploadIdentity.supportsRecoveryProtocol(bad));
    assertNull(VoiceManualUploadIdentity.RecoveryOffer.from(7,SAMPLE_ID,sha,SAMPLE_ID,sha,"turn-a",false));
    assertNull(VoiceManualUploadIdentity.RecoveryOffer.from(7,SAMPLE_ID,sha,SAMPLE_ID,sha,"../turn",true));
    assertNull(VoiceManualUploadIdentity.RecoveryOffer.from(7,SAMPLE_ID,sha,SAMPLE_ID,"bad","turn-a",true));
    VoiceManualUploadIdentity.RecoveryOffer offer=VoiceManualUploadIdentity.RecoveryOffer.from(
        7,SAMPLE_ID,sha,SAMPLE_ID,sha,"turn-a",true);
    assertNotNull(offer);
    assertTrue(offer.mayConfirm(offer,7,SAMPLE_ID,sha,true,true,true));
    assertFalse(offer.mayConfirm(null,7,SAMPLE_ID,sha,true,true,true));
    assertFalse(offer.mayConfirm(offer,8,SAMPLE_ID,sha,true,true,true));
    assertFalse(offer.mayConfirm(offer,7,SAMPLE_ID,sha,false,true,true));
    assertFalse(offer.mayConfirm(offer,7,SAMPLE_ID,sha,true,false,true));
    assertFalse(offer.mayConfirm(offer,7,SAMPLE_ID,sha,true,true,false));
    assertFalse(offer.mayConfirm(offer,7,"another",sha,true,true,true));
    assertTrue(offer.matchesRecording(VoiceManualUploadIdentity.resolve(SAMPLE_ID,sha,ORIGINAL)));
    assertFalse(offer.matchesRecording(VoiceManualUploadIdentity.resolve("","",ORIGINAL)));
  }

}
