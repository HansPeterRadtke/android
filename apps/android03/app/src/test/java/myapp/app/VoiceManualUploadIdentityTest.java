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

  @Test public void staleManualServerFinalDoesNotAcknowledgeDifferentAudio() {
    assertTrue(VoiceManualUploadIdentity.matchesServerFinalId(SAMPLE_ID,SAMPLE_ID,true));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalId(SAMPLE_ID,
        "fedcba9876543210fedcba9876543210",true));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalId("",SAMPLE_ID,true));
    assertTrue(VoiceManualUploadIdentity.matchesServerFinalId(SAMPLE_ID,"",true));
    assertTrue(VoiceManualUploadIdentity.matchesServerFinalId(SAMPLE_ID,null,true));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalId("",SAMPLE_ID,false));
  }

  @Test public void lateManualAsrMustNotBecomeCurrentDraftAfterCaptureWasCleared() {
    // Only manual recognition has a nonempty upload ID; automatic recognition
    // carries no ID. A late manual reply from the same socket may arrive after
    // the user clears/replaces a recording, even without reconnecting.
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalId("",SAMPLE_ID,false));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalId(SAMPLE_ID,SAMPLE_ID,false));
    assertFalse(VoiceManualUploadIdentity.matchesServerFinalId("",SAMPLE_ID,true));
    assertTrue(VoiceManualUploadIdentity.matchesServerFinalId("","",false));
    assertTrue(VoiceManualUploadIdentity.matchesServerFinalId("",null,false));
  }

  @Test public void exactSha256VectorAndCanonicalFormat() {
    assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
        VoiceManualUploadIdentity.sha256("hello".getBytes(StandardCharsets.UTF_8)));
    assertFalse(VoiceManualUploadIdentity.validId(null));
    assertFalse(VoiceManualUploadIdentity.validId(""));
    assertFalse(VoiceManualUploadIdentity.validSha256("a"));
  }
}
