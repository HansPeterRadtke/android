package myapp.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.view.accessibility.AccessibilityNodeInfo;
import android.app.Activity;
import android.content.Intent;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.View;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.List;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Real Android UI regression restricted to a separately provisioned OFFLINE
 * emulator. NEVER run on the owner's physical phone or another QA emulator.
 * No network access, bearer credential, microphone or SWAAG action is needed.
 * Without the exact ephemeral app-private marker the test is SKIPPED.
 */
@RunWith(AndroidJUnit4.class)
public final class VoiceAgentOfflineInterfaceTest {
  private static final String MARKER = "voice_offline_ui_canary";
  private static final String OFFLINE_PROOF = "offline-voice-agent-ui-acceptance-v1";
  private static final String PREFS = "voice_agent_history";
  private static final String AUTO_STT = "transcribe_automatically_v1";
  private static final String AUTO_SEND = "send_automatically_v3";

  private Context isolatedContext() throws Exception {
    Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    String model = (Build.MODEL + " " + Build.FINGERPRINT).toLowerCase(Locale.ROOT);
    Assume.assumeTrue("requires emulator", model.contains("sdk") || model.contains("generic"));
    File marker = new File(context.getFilesDir(), MARKER);
    Assume.assumeTrue("requires uniquely staged offline QA marker", marker.isFile());
    String contents = new String(Files.readAllBytes(marker.toPath()), StandardCharsets.UTF_8).trim();
    Assume.assumeTrue("wrong test receipt", OFFLINE_PROOF.equals(contents));
    Assume.assumeFalse("must never touch an already authenticated voice device",
        VoiceCredentialVault.configured(context));
    return context;
  }

  private static AccessibilityNodeInfo scrollingView(AccessibilityNodeInfo root) {
    if (root == null) return null;
    if (root.isScrollable() && root.isVisibleToUser()) return root;
    for (int i=0;i<root.getChildCount();i++) {
      AccessibilityNodeInfo child=scrollingView(root.getChild(i));
      if (child!=null) return child;
    }
    return null;
  }
  private static AccessibilityNodeInfo findVisible(Instrumentation instrument, String id)
      throws Exception {
    UiAutomation automation=instrument.getUiAutomation();
    for (int attempts=0;attempts<22;attempts++) {
      instrument.waitForIdleSync();
      AccessibilityNodeInfo root=automation.getRootInActiveWindow();
      if (root!=null) {
        for (AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByViewId(id)) {
          if(node.isVisibleToUser()) return node;
        }
        AccessibilityNodeInfo scroller=scrollingView(root);
        if(scroller!=null)scroller.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
      }
      Thread.sleep(70L);
    }
    throw new AssertionError("Android UI control not visible: "+id);
  }
  private static AccessibilityNodeInfo voiceControl(Instrumentation instrument,String id)
      throws Exception {
    return findVisible(instrument,"com.multiverse.voiceclient:id/"+id);
  }
  private static void clickControl(AccessibilityNodeInfo node) {
    assertTrue("Accessibility action did not click visible control",node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
  }

  @Test public void manualTranscriptionAndSafeResumePersistAcrossActivityRecreation() throws Exception {
    Context context = isolatedContext();
    SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    boolean hadStt = prefs.contains(AUTO_STT);
    boolean previousStt = prefs.getBoolean(AUTO_STT, true);
    boolean hadSend = prefs.contains(AUTO_SEND);
    boolean previousSend = prefs.getBoolean(AUTO_SEND, false);
    try {
      assertTrue(prefs.edit().putBoolean(AUTO_STT, true)
          .putBoolean(AUTO_SEND, false).commit());
      // Use Android's native Instrumentation lifecycle. Some minified
      // instrumentation APKs omit the optional AndroidX ActivityScenario
      // ListenableFuture runtime; that failure occurs before UI assertions.
      // This path tests the SAME real Activity without weakening app R8.
      Instrumentation instrument = InstrumentationRegistry.getInstrumentation();
      Intent launch = new Intent(context, GeneralVoiceAgentActivity.class);
      launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
      GeneralVoiceAgentActivity initial =
          (GeneralVoiceAgentActivity) instrument.startActivitySync(launch);
      instrument.waitForIdleSync();
      try {
        MaterialButton settings = initial.findViewById(R.id.voice_settings);
        assertNotNull(settings);
        assertTrue(settings.getVisibility() == View.VISIBLE);
        assertNotNull(initial.findViewById(R.id.voice_draft));
        instrument.runOnMainSync(settings::performClick);
        AccessibilityNodeInfo autoStt=voiceControl(instrument,"voice_auto_transcribe");
        assertTrue(autoStt.isChecked());
        clickControl(autoStt);
        AccessibilityNodeInfo autoSend=voiceControl(instrument,"voice_auto_send");
        assertTrue(!autoSend.isChecked() && !autoSend.isEnabled());
        assertEquals(false, prefs.getBoolean(AUTO_STT, true));
        assertEquals(false, prefs.getBoolean(AUTO_SEND, true));

        // Explicitly return to automatic transcription. Merely resuming the
        // microphone must NOT silently grant automatic Send authority.
        clickControl(voiceControl(instrument,"voice_auto_transcribe"));
        assertTrue(voiceControl(instrument,"voice_auto_transcribe").isChecked());
        AccessibilityNodeInfo resumedSend=voiceControl(instrument,"voice_auto_send");
        assertTrue(!resumedSend.isChecked() && resumedSend.isEnabled());
        assertTrue(prefs.getBoolean(AUTO_STT, false));
        assertEquals(false, prefs.getBoolean(AUTO_SEND, true));
        clickControl(findVisible(instrument,"android:id/button1"));

        String privateDraft = "W164 offline unsent voice draft stays local";
        instrument.runOnMainSync(() -> {
          TextInputEditText editor = initial.findViewById(R.id.voice_draft);
          editor.setText(privateDraft);
        });
        instrument.waitForIdleSync();
        instrument.runOnMainSync(initial::recreate);
        instrument.waitForIdleSync();
        AccessibilityNodeInfo restoredDraft=voiceControl(instrument,"voice_draft");
        assertEquals(privateDraft,String.valueOf(restoredDraft.getText()));
        clickControl(voiceControl(instrument,"voice_settings"));
        assertTrue(voiceControl(instrument,"voice_auto_transcribe").isChecked());
        AccessibilityNodeInfo sendAfterRestart=voiceControl(instrument,"voice_auto_send");
        assertTrue(!sendAfterRestart.isChecked() && sendAfterRestart.isEnabled());
        clickControl(findVisible(instrument,"android:id/button1"));
        assertEquals(privateDraft, prefs.getString("current_message_v1", ""));
      } finally {
        instrument.runOnMainSync(() -> {
          if (!initial.isFinishing() && !initial.isDestroyed()) initial.finish();
        });
      }
    } finally {
      SharedPreferences.Editor editor = prefs.edit();
      if (hadStt) editor.putBoolean(AUTO_STT, previousStt);
      else editor.remove(AUTO_STT);
      if (hadSend) editor.putBoolean(AUTO_SEND, previousSend);
      else editor.remove(AUTO_SEND);
      editor.commit();
    }
  }
}
