package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;

public class VoiceStreamingPlaybackPolicyTest {
  @Test public void streamingWaitsForEnoughPCMToAvoidMeasuredEarlyChunkGap() {
    VoiceStreamingPlaybackPolicy policy = new VoiceStreamingPlaybackPolicy(true);
    // Measured warm Jetson<->Nitro streaming source, eight PCM chunks.
    // With first-chunk autoplay, an ideal player ran out by 312 ms.
    assertFalse(policy.shouldStart(0, false));
    assertFalse(policy.shouldStart(80, false));
    assertFalse(policy.shouldStart(160, false));
    assertFalse(policy.shouldStart(400, false));
    assertTrue(policy.shouldStart(1280, false));
    assertFalse(policy.shouldStart(2560, false));
  }

  @Test public void shortSpeechMustStartAtNetworkEndWithoutHanging() {
    VoiceStreamingPlaybackPolicy policy = new VoiceStreamingPlaybackPolicy(true);
    assertFalse(policy.shouldStart(160, false));
    assertTrue(policy.shouldStart(160, true));
    assertFalse(policy.shouldStart(160, true));
  }

  @Test public void emptySpeechCannotStartEvenAtEnd() {
    VoiceStreamingPlaybackPolicy policy = new VoiceStreamingPlaybackPolicy(true);
    assertFalse(policy.shouldStart(0, true));
    assertFalse(policy.shouldStart(0, false));
  }

  @Test public void manualPlaybackNeverAutoStarts() {
    VoiceStreamingPlaybackPolicy policy = new VoiceStreamingPlaybackPolicy(false);
    assertFalse(policy.shouldStart(1280, false));
    assertFalse(policy.shouldStart(1280, true));
  }

  @Test public void manualPlayCancelsPendingAutomaticStart() {
    VoiceStreamingPlaybackPolicy policy = new VoiceStreamingPlaybackPolicy(true);
    assertFalse(policy.shouldStart(80, false));
    policy.suppressPendingAutoStart();
    assertFalse(policy.shouldStart(600, false));
    assertFalse(policy.shouldStart(600, true));
  }

  @Test public void postedAutoplayCannotOutliveCancelOrReplacement() {
    assertTrue(VoiceStreamingPlaybackPolicy.isCurrentStart(77L, 77L));
    assertFalse(VoiceStreamingPlaybackPolicy.isCurrentStart(77L, 78L));
    assertFalse(VoiceStreamingPlaybackPolicy.isCurrentStart(77L, 79L));
  }
}
