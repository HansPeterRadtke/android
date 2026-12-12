package myapp.app;

import static org.junit.Assert.*;

import android.Manifest;
import android.os.SystemClock;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.rule.GrantPermissionRule;
import com.google.android.material.button.MaterialButton;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/** Actual Android AudioTrack checks on a disposable, unpaired virtual device. */
@RunWith(AndroidJUnit4.class)
public class PlaybackContinuityUiTest {
  @Rule public GrantPermissionRule permissions = GrantPermissionRule.grant(
      Manifest.permission.RECORD_AUDIO, Manifest.permission.BLUETOOTH_CONNECT);

  private static VoicePcmPlayerView player(MainActivity a) {
    return a.findViewById(R.id.voice_assistant_player);
  }

  private static MaterialButton control(VoicePcmPlayerView p, int id) {
    return p.findViewById(id);
  }

  private static int position(ActivityScenario<MainActivity> s) {
    AtomicInteger n = new AtomicInteger();
    s.onActivity(a -> n.set(player(a).currentMs()));
    return n.get();
  }

  private static boolean stopped(ActivityScenario<MainActivity> s) {
    AtomicInteger b = new AtomicInteger();
    s.onActivity(a -> b.set(control(player(a),R.id.voice_player_play_pause)
        .getText().toString().equals(a.getString(R.string.play)) ? 1 : 0));
    return b.get()==1;
  }

  private static void until(BooleanSupplier condition, long limit, String message) {
    long deadline = SystemClock.elapsedRealtime()+limit;
    while (!condition.getAsBoolean() && SystemClock.elapsedRealtime()<deadline)
      SystemClock.sleep(25L);
    assertTrue(message,condition.getAsBoolean());
  }

  private static VoicePlaybackTarget identity() {
    return new VoicePlaybackTarget("fixture-playback","0123456789abcdef0123456789abcdef",1,1L,true);
  }

  private static byte[] pcm(int ms) {
    byte[] data = new byte[32*ms]; // configured 16 kHz, PCM16 mono
    for (int i=0;i<data.length/2;i++) {
      short v=(short)(Math.sin(i*2*Math.PI*180/16000)*1500);
      data[2*i]=(byte)v;
      data[2*i+1]=(byte)(v>>8);
    }
    return data;
  }

  @Test public void actualTrackPauseResumeCompletesOriginalIdentity() {
    AtomicInteger receipts=new AtomicInteger(), failures=new AtomicInteger();
    AtomicReference<VoicePlaybackTarget> proof=new AtomicReference<>();
    VoicePlaybackTarget expected=identity();
    try (ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)) {
      s.onActivity(a -> {
        VoicePcmPlayerView p=player(a);
        p.setRemoteStopListener(null);
        p.setPlaybackCompletedListener(t -> {proof.set(t);receipts.incrementAndGet();});
        p.setPlaybackFailureListener((live,t) -> failures.incrementAndGet());
        p.startStream(false,true,false,expected);
        assertTrue(p.append(pcm(4000)));
        p.endStream();
        control(p,R.id.voice_player_play_pause).performClick();
      });
      until(() -> position(s)>=250,5000,"track never began playing");
      s.onActivity(a -> {
        VoicePcmPlayerView p=player(a);
        assertTrue("fixture completed before pause",p.currentMs()<3500);
        int before=p.currentMs();
        control(p,R.id.voice_player_play_pause).performClick();
        assertTrue("pause jumped past confirmed playback",p.currentMs()<=before+150);
      });
      int paused=position(s);
      SystemClock.sleep(200L);
      assertEquals(paused,position(s));
      assertEquals(0,receipts.get());
      s.onActivity(a -> control(player(a),R.id.voice_player_play_pause).performClick());
      until(() -> receipts.get()==1,12000,"resumed track failed full playback receipt");
      assertSame(expected,proof.get());
      assertEquals(0,failures.get());
      assertEquals(4000,position(s));
    }
  }

  @Test public void actualTrackForwardSeekDoesNotCertifySkippedAudio() {
    AtomicInteger receipts=new AtomicInteger(), failures=new AtomicInteger();
    try (ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)) {
      s.onActivity(a -> {
        VoicePcmPlayerView p=player(a);
        p.setRemoteStopListener(null);
        p.setPlaybackCompletedListener(t -> receipts.incrementAndGet());
        p.setPlaybackFailureListener((live,t) -> failures.incrementAndGet());
        p.startStream(false,true,false,identity());
        assertTrue(p.append(pcm(8000)));
        p.endStream();
        control(p,R.id.voice_player_forward).performClick();
        assertEquals(5000,p.currentMs());
        control(p,R.id.voice_player_play_pause).performClick();
      });
      until(() -> position(s)==8000 && stopped(s),10000,"seeked track did not drain");
      assertEquals(0,receipts.get());
      assertEquals(0,failures.get());
    }
  }

  @Test public void staticReplayWaitsForTrackHeadRatherThanLastWrite() {
    AtomicInteger failures=new AtomicInteger();
    try (ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)) {
      long start=SystemClock.elapsedRealtime();
      s.onActivity(a -> {
        VoicePcmPlayerView p=player(a);
        p.setPlaybackFailureListener((live,t) -> failures.incrementAndGet());
        p.setStaticPcm(pcm(1200));
        control(p,R.id.voice_player_play_pause).performClick();
      });
      until(() -> position(s)==1200 && stopped(s),8000,"static track did not drain");
      assertTrue("replay ended before virtual output could play the recording",
          SystemClock.elapsedRealtime()-start>=1000);
      assertEquals(0,failures.get());
    }
  }
}
