package myapp.app;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;
import static myapp.app.VoiceServiceHealth.Notice.*;

public class VoiceServiceHealthTest {
  static Map<String,Object> components(boolean manual, boolean classifier) {
    Map<String,Object> x=new HashMap<>();
    for (String k:new String[]{"server","stt","stt_quality","tts","storage"}) x.put(k,true);
    x.put("agent",manual && classifier);
    x.put("agent_manual_dependencies",manual);
    x.put("turn_classifier_dependency",classifier);
    x.put("manual_review_dependencies",manual);
    return x;
  }

  @Test public void unavailableClassifierIsNotUnavailableDialogue() {
    VoiceServiceHealth h=VoiceServiceHealth.from(components(true,false)::get);
    assertEquals(MANUAL_REVIEW_CLASSIFIER_UNAVAILABLE,h.notice());
    assertTrue(h.manualReviewReportedReady());
    assertFalse(VoiceAutomationPolicy.effectiveAutoSend(true,true));
    assertEquals(DIALOGUE_UNAVAILABLE,VoiceServiceHealth.from(components(false,false)::get).notice());
    assertEquals(DEPENDENCIES_READY,VoiceServiceHealth.from(components(true,true)::get).notice());
  }

  @Test public void legacyFailureDoesNotInventManualAvailability() {
    Map<String,Object> x=components(true,false);
    x.remove("agent_manual_dependencies");
    x.remove("turn_classifier_dependency");
    x.remove("manual_review_dependencies");
    VoiceServiceHealth h=VoiceServiceHealth.from(x::get);
    assertEquals(FULL_SERVICE_UNAVAILABLE,h.notice());
    assertFalse(h.manualReviewReportedReady());
    x.put("agent",true);
    assertEquals(DEPENDENCIES_READY,VoiceServiceHealth.from(x::get).notice());
    x.remove("storage");
    assertEquals(CHECKING,VoiceServiceHealth.from(x::get).notice());
  }

  @Test public void contradictoryOrNonbooleanContractCannotAdvertiseManualReady() {
    for (String key:new String[]{"agent","agent_manual_dependencies","turn_classifier_dependency",
                                  "manual_review_dependencies","server","stt_quality","storage"}) {
      Map<String,Object> x=components(true,false);
      x.put(key,"true");
      VoiceServiceHealth h=VoiceServiceHealth.from(x::get);
      assertFalse(key,h.manualReviewReportedReady());
      assertEquals(key,CHECKING,h.notice());
    }
    Map<String,Object> inconsistent=components(true,false);
    inconsistent.put("agent",true);
    assertEquals(CHECKING,VoiceServiceHealth.from(inconsistent::get).notice());
    inconsistent=components(true,false);
    inconsistent.put("manual_review_dependencies",false);
    assertEquals(CHECKING,VoiceServiceHealth.from(inconsistent::get).notice());
  }

  @Test public void staleRefreshAndMissingSnapshotCannotRetainReadyState() {
    Map<String,Object> x=components(true,true);
    x.put("refresh_pending",true);
    assertEquals(CHECKING,VoiceServiceHealth.from(x::get).notice());
    x.put("refresh_pending","false");
    assertEquals(CHECKING,VoiceServiceHealth.from(x::get).notice());
    assertEquals(CHECKING,VoiceServiceHealth.from(null).notice());
  }

  @Test public void reportsActualDependencyFailuresWithoutClaimingTypedSendWorks() {
    for (String k:new String[]{"stt","stt_quality","storage","tts","server"}) {
      Map<String,Object> x=components(true,true);
      x.put(k,false);
      x.put("manual_review_dependencies",false);
      VoiceServiceHealth h=VoiceServiceHealth.from(x::get);
      assertFalse(h.manualReviewReportedReady());
      VoiceServiceHealth.Notice n=
          k.equals("storage")?STORAGE_UNAVAILABLE:k.equals("tts")?PLAYBACK_UNAVAILABLE:
          k.equals("server")?SERVER_UNAVAILABLE:TRANSCRIPTION_UNAVAILABLE;
      assertEquals(k,n,h.notice());
    }
  }

  @Test public void actualStageErrorInvalidatesManualReadiness() {
    VoiceServiceHealth h=VoiceServiceHealth.from(components(true,false)::get);
    assertEquals(DIALOGUE_UNAVAILABLE,h.withFailure("agent").notice());
    assertEquals(TRANSCRIPTION_UNAVAILABLE,h.withFailure("stt").notice());
    assertEquals(PLAYBACK_UNAVAILABLE,h.withFailure("tts").notice());
    assertFalse(h.withFailure("llm").manualReviewReportedReady());
  }
}
