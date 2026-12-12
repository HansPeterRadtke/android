package myapp.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

import java.io.ByteArrayOutputStream;

/** Bounded PCM player for a static recording or a growing server audio stream. */
@SuppressLint("ViewConstructor")
final class VoicePcmPlayerView extends LinearLayout {
  private static final int SAMPLE_WIDTH = 2;
  private static final int CHANNELS = 1;
  private static final int JUMP_MS = 5000;

  private static final class PcmBuffer extends ByteArrayOutputStream {
    PcmBuffer(int initial) { super(initial); }
    synchronized boolean appendBounded(byte[] value, int maxBytes) {
      if (value == null || value.length == 0) return true;
      if (count + value.length > maxBytes) return false;
      write(value, 0, value.length);
      return true;
    }
    synchronized int copyFrom(int offset, byte[] target) {
      if (offset < 0 || offset >= count) return 0;
      int length = Math.min(target.length, count - offset);
      System.arraycopy(buf, offset, target, 0, length);
      return length;
    }
    synchronized int bytes() { return count; }
    synchronized byte[] snapshot() { return toByteArray(); }
    synchronized void replace(byte[] value) {
      reset();
      if (value != null) write(value, 0, value.length);
    }
  }

  private final int sampleRate;
  private final int maxBytes;
  private final Object lock = new Object();
  private final PcmBuffer buffer;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final TextView title;
  private final TextView currentTime;
  private final TextView remainingTime;
  private final TextView totalTime;
  private final MaterialButton playPause;
  private final MaterialButton stop;
  private final MaterialButton back;
  private final MaterialButton forward;
  private final SeekBar seek;
  private AudioTrack track;
  private final VoicePlaybackProgress progress = new VoicePlaybackProgress(SAMPLE_WIDTH * CHANNELS);
  private Thread thread;
  private volatile boolean playing;
  private volatile boolean streamOpen;
  private volatile boolean remoteCancelable;
  private volatile boolean autoHideAfterNaturalFinish;
  private VoiceStreamingPlaybackPolicy autoStartPolicy = new VoiceStreamingPlaybackPolicy(false);
  private volatile int positionBytes;
  private volatile long serial;
  private VoicePlaybackTarget remoteTarget;
  interface PlaybackTargetListener { void onTarget(VoicePlaybackTarget target); }
  private PlaybackTargetListener remoteStopListener;
  private PlaybackTargetListener playbackCompletedListener;
  interface PlaybackFailureListener {
    void onFailure(boolean interruptedLiveAssistantAudio, VoicePlaybackTarget target);
  }
  private PlaybackFailureListener playbackFailureListener;
  private boolean playbackCompletionSent;
  private boolean userSeeking;

  VoicePcmPlayerView(Context context, int sampleRate, int maxBytes, String label) {
    super(context);
    this.sampleRate = sampleRate;
    this.maxBytes = maxBytes;
    this.buffer = new PcmBuffer(Math.min(maxBytes, sampleRate * SAMPLE_WIDTH * 4));
    setOrientation(VERTICAL);
    setPadding(dp(8), dp(6), dp(8), dp(6));
    setVisibility(GONE);

    title = new TextView(context);
    title.setText(label);
    title.setTextSize(12);
    addView(title, matchWrap());

    LinearLayout transportRow = new LinearLayout(context);
    transportRow.setOrientation(HORIZONTAL);
    LinearLayout seekControlsRow = new LinearLayout(context);
    seekControlsRow.setOrientation(HORIZONTAL);
    playPause = button(context, R.string.play);
    playPause.setId(R.id.voice_player_play_pause);
    stop = button(context, R.string.stop_audio);
    stop.setId(R.id.voice_player_stop);
    back = button(context, R.string.jump_back);
    back.setId(R.id.voice_player_back);
    forward = button(context, R.string.jump_forward);
    forward.setId(R.id.voice_player_forward);
    transportRow.addView(playPause, weighted());
    transportRow.addView(stop, weighted());
    seekControlsRow.addView(back, weighted());
    seekControlsRow.addView(forward, weighted());
    addView(transportRow, matchWrap());
    addView(seekControlsRow, matchWrap());

    seek = new SeekBar(context);
    seek.setId(R.id.voice_player_seek);
    seek.setMax(1);
    addView(seek, matchWrap());
    LinearLayout timeRow = new LinearLayout(context);
    timeRow.setOrientation(HORIZONTAL);
    currentTime = timeValue(context, Gravity.START);
    currentTime.setId(R.id.voice_player_current);
    remainingTime = timeValue(context, Gravity.CENTER);
    remainingTime.setId(R.id.voice_player_remaining);
    totalTime = timeValue(context, Gravity.END);
    totalTime.setId(R.id.voice_player_total);
    timeRow.addView(currentTime, weighted());
    timeRow.addView(remainingTime, weighted());
    timeRow.addView(totalTime, weighted());
    addView(timeRow, matchWrap());

    playPause.setOnClickListener(v -> toggle());
    stop.setOnClickListener(v -> stopFromUser());
    back.setOnClickListener(v -> jump(-JUMP_MS));
    forward.setOnClickListener(v -> jump(JUMP_MS));
    seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
        if (fromUser && userSeeking) seekToMs(progress);
      }
      @Override public void onStartTrackingTouch(SeekBar bar) { userSeeking = true; }
      @Override public void onStopTrackingTouch(SeekBar bar) { userSeeking = false; seekToMs(bar.getProgress()); }
    });
    handler.post(ticker);
  }

  void setRemoteStopListener(PlaybackTargetListener listener) { remoteStopListener = listener; }
  void setPlaybackCompletedListener(PlaybackTargetListener listener) { playbackCompletedListener = listener; }
  void setPlaybackFailureListener(PlaybackFailureListener listener) { playbackFailureListener = listener; }

  boolean startStream(boolean autoPlay, boolean cancelable, boolean autoHideAfterFinish) {
    return startStream(autoPlay, cancelable, autoHideAfterFinish, null);
  }

  boolean startStream(boolean autoPlay, boolean cancelable, boolean autoHideAfterFinish,
      VoicePlaybackTarget target) {
    final long startedSerial;
    synchronized (lock) {
      serial++;
      startedSerial = serial;
      stopTrackLocked();
      buffer.replace(null);
      progress.reset();
      positionBytes = 0;
      streamOpen = true;
      remoteCancelable = cancelable;
      remoteTarget = target;
      playbackCompletionSent = false;
      autoHideAfterNaturalFinish = autoHideAfterFinish;
      autoStartPolicy = new VoiceStreamingPlaybackPolicy(autoPlay);
      playing = false;
    }
    Runnable show = () -> {
      if (serial == startedSerial) { setVisibility(VISIBLE); updateUi(); }
    };
    if (Looper.myLooper() == Looper.getMainLooper()) show.run(); else post(show);
    return true;
  }

  boolean append(byte[] pcm) {
    boolean ok;
    boolean autoStart;
    long expectedSerial;
    synchronized (lock) {
      ok = (pcm == null || pcm.length % (SAMPLE_WIDTH * CHANNELS) == 0)
          && buffer.appendBounded(pcm, maxBytes);
      autoStart = ok && autoStartPolicy.shouldStart(bytesToMs(buffer.bytes()), !streamOpen);
      expectedSerial = serial;
    }
    if (ok) {
      post(() -> {
        if (autoStart) startPlayingIfCurrent(expectedSerial);
        else updateUi();
      });
    }
    return ok;
  }

  void endStream() {
    boolean autoStart;
    long expectedSerial;
    synchronized (lock) {
      streamOpen = false;
      // Even a one-word answer shorter than the startup reserve must play.
      autoStart = autoStartPolicy.shouldStart(bytesToMs(buffer.bytes()), true);
      expectedSerial = serial;
    }
    post(() -> {
      if (autoStart) startPlayingIfCurrent(expectedSerial);
      else updateUi();
    });
  }

  void cancelStream() {
    boolean hide;
    final long stoppedSerial;
    synchronized (lock) {
      hide = autoHideAfterNaturalFinish;
      streamOpen = false;
      playing = false;
      remoteCancelable = false;
      remoteTarget = null;
      playbackCompletionSent = false;
      autoStartPolicy = new VoiceStreamingPlaybackPolicy(false);
      serial++;
      stoppedSerial = serial;
      stopTrackLocked();
    }
    post(() -> {
      if (serial == stoppedSerial) { if (hide) setVisibility(GONE); updateUi(); }
    });
  }

  void setStaticPcm(byte[] pcm) {
    synchronized (lock) {
      serial++;
      playing = false;
      streamOpen = false;
      remoteCancelable = false;
      remoteTarget = null;
      playbackCompletionSent = false;
      autoHideAfterNaturalFinish = false;
      autoStartPolicy = new VoiceStreamingPlaybackPolicy(false);
      stopTrackLocked();
      buffer.replace(pcm);
      progress.reset();
      positionBytes = 0;
    }
    setVisibility(pcm != null && pcm.length > 0 ? VISIBLE : GONE);
    updateUi();
  }

  byte[] snapshot() { synchronized (lock) { return buffer.snapshot(); } }
  boolean hasAudio() { synchronized (lock) { return buffer.bytes() > 0; } }
  boolean isStreamOpen() { return streamOpen; }
  int availableMs() { synchronized (lock) { return bytesToMs(buffer.bytes()); } }
  int currentMs() {
    synchronized (lock) {
      if (playing && track != null) {
        observePlaybackLocked();
        return bytesToMs(progress.playedPosition());
      }
      return bytesToMs(positionBytes);
    }
  }

  private void observePlaybackLocked() {
    try { if (track != null) progress.observe(track.getPlaybackHeadPosition()); }
    catch (IllegalStateException ignored) {
      // Retain the last confirmed head, never infer unheard frames.
    }
  }

  private void toggle() {
    if (playing) pausePlaying(); else startPlaying();
  }

  private void startPlaying() {
    startPlayingIfCurrent(-1L);
  }

  private void startPlayingIfCurrent(long expectedSerial) {
    synchronized (lock) {
      // UI messages posted from a previous audio stream may run AFTER the
      // user stops listening or a replacement stream has taken ownership.
      if (expectedSerial >= 0L
          && !VoiceStreamingPlaybackPolicy.isCurrentStart(expectedSerial, serial)) return;
      if (playing || (buffer.bytes() == 0 && !streamOpen)) return;
      autoStartPolicy.suppressPendingAutoStart();
      if (positionBytes >= buffer.bytes() && !streamOpen) positionBytes = 0;
      serial++;
      playing = true;
      stopTrackLocked();
      progress.begin(positionBytes);
      initTrackLocked();
      track.play();
      long mine = serial;
      thread = new Thread(() -> playbackLoop(mine), "voice-pcm-player");
      thread.start();
    }
    updateUi();
  }

  private void pausePlaying() {
    synchronized (lock) {
      playing = false;
      serial++;
      try { if (track != null) track.pause(); } catch (Exception ignored) {}
      observePlaybackLocked();
      // The write cursor includes audio not yet heard. Recreate the track
      // from the last confirmed played position, not its queued position.
      positionBytes = progress.playedPosition();
      stopTrackLocked();
    }
    updateUi();
  }

  private void stopFromUser() {
    VoicePlaybackTarget stoppedTarget;
    boolean hide;
    final long stoppedSerial;
    synchronized (lock) {
      // A live reply can still be audible after the network end marker.
      // Capture its identity before a different stream replaces the player.
      stoppedTarget = (streamOpen || (remoteCancelable && !playbackCompletionSent))
          ? remoteTarget : null;
      remoteTarget = null;
      hide = autoHideAfterNaturalFinish;
      streamOpen = false;
      playing = false;
      remoteCancelable = false;
      playbackCompletionSent = false;
      autoStartPolicy = new VoiceStreamingPlaybackPolicy(false);
      serial++;
      stoppedSerial = serial;
      positionBytes = 0;
      progress.reset();
      stopTrackLocked();
    }
    if (hide && serial == stoppedSerial) setVisibility(GONE);
    if (stoppedTarget != null && remoteStopListener != null)
      remoteStopListener.onTarget(stoppedTarget);
    updateUi();
  }

  private void jump(int deltaMs) { seekToMs(currentMs() + deltaMs); }

  private void seekToMs(int value) {
    int target = VoicePlayerMath.clampMs(value, availableMs());
    synchronized (lock) {
      if (playing) observePlaybackLocked();
      positionBytes = aligned(msToBytes(target));
      if (playing) {
        serial++;
        stopTrackLocked();
        progress.begin(positionBytes);
        initTrackLocked();
        track.play();
        long mine = serial;
        thread = new Thread(() -> playbackLoop(mine), "voice-pcm-player");
        thread.start();
      }
    }
    updateUi();
  }

  private void playbackLoop(long mine) {
    byte[] chunk = new byte[Math.max(960, sampleRate * SAMPLE_WIDTH / 20)];
    boolean hide = false;
    PlaybackTargetListener audibleReceipt = null;
    VoicePlaybackTarget receiptTarget = null;
    boolean playbackFailed = false;
    boolean failureWasLive = false;
    VoicePlaybackTarget failedTarget = null;
    long failureSerial = -1L;
    VoicePlaybackWriteHealth writeHealth = new VoicePlaybackWriteHealth();
    try {
      playback: while (playing && serial == mine) {
        final AudioTrack target;
        final int got;
        final boolean awaitingMedia;
        synchronized (lock) {
          if (!playing || serial != mine || track == null) break;
          target = track;
          got = buffer.copyFrom(positionBytes, chunk);
          awaitingMedia = streamOpen;
        }
        if (got > 0) {
          int written;
          try {
            written = target.write(chunk, 0, got, AudioTrack.WRITE_BLOCKING);
          } catch (IllegalStateException failure) {
            written = AudioTrack.ERROR_INVALID_OPERATION;
          }
          synchronized (lock) {
            if (serial != mine || target != track || !playing) break;
            written = writeHealth.check(written, true);
            progress.written(written, got);
            positionBytes += written;
            observePlaybackLocked();
          }
          if (written == 0) Thread.sleep(15L);
        } else if (awaitingMedia) {
          Thread.sleep(15L);
        } else {
          // All players must drain the actual track, including static
          // replay. AudioTrack's head is relative to this track's start.
          long deadline = SystemClock.elapsedRealtime() + 5000L;
          while (true) {
            synchronized (lock) {
              if (serial != mine || track != target || !playing) break;
              observePlaybackLocked();
              int total = buffer.bytes();
              // A final append and end marker may race the empty-buffer
              // observation. Do not drain or acknowledge before writing it.
              if (streamOpen || positionBytes < total) continue playback;
              if (progress.drained(total)) {
                boolean complete = progress.wholeStreamPlayed(total);
                if (complete && remoteCancelable && !playbackCompletionSent) {
                  playbackCompletionSent = true;
                  audibleReceipt = playbackCompletedListener;
                  receiptTarget = remoteTarget;
                }
                // A manual seek may intentionally skip audio; never call
                // that a full live reply or hide its incomplete controls.
                hide = autoHideAfterNaturalFinish && (!remoteCancelable || complete);
                positionBytes = progress.playedPosition();
                playing = false;
                stopTrackLocked();
                break;
              }
              if (SystemClock.elapsedRealtime() >= deadline)
                throw new IllegalStateException("Speaker playback head did not drain");
            }
            Thread.sleep(15L);
          }
          break;
        }
      }
    } catch (IllegalStateException outputFailure) {
      synchronized (lock) {
        if (serial == mine && playing) {
          observePlaybackLocked();
          positionBytes = progress.playedPosition();
          playbackFailed = true;
          failureWasLive = remoteCancelable;
          failedTarget = remoteTarget;
          remoteTarget = null;
          playing = false;
          streamOpen = false;
          remoteCancelable = false;
          playbackCompletionSent = false;
          autoStartPolicy.suppressPendingAutoStart();
          serial++;
          failureSerial = serial;
          stopTrackLocked();
        }
      }
    } catch (InterruptedException ignored) {
      Thread.currentThread().interrupt();
    } finally {
      if (audibleReceipt != null && receiptTarget != null) {
        // Proof and immutable identity were captured under the same lock
        // before any replacement. Persist without awaiting a UI callback.
        audibleReceipt.onTarget(receiptTarget);
      }
      if (playbackFailed) {
        final long failedSerial = failureSerial;
        final boolean affectedLiveStream = failureWasLive;
        final VoicePlaybackTarget affectedTarget = failedTarget;
        final PlaybackFailureListener listener = playbackFailureListener;
        if (listener != null) handler.post(() -> {
          if (serial == failedSerial) listener.onFailure(affectedLiveStream, affectedTarget);
        });
      }
      final boolean hideCurrent = hide;
      post(() -> { if (hideCurrent && serial == mine) setVisibility(GONE); updateUi(); });
    }
  }

  private void initTrackLocked() {
    int min = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
    track = new AudioTrack.Builder()
        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(new AudioFormat.Builder().setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
        .setBufferSizeInBytes(Math.max(min, sampleRate * SAMPLE_WIDTH / 2))
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build();
  }

  private void stopTrackLocked() {
    try { if (track != null) track.pause(); } catch (Exception ignored) {}
    try { if (track != null) track.flush(); } catch (Exception ignored) {}
    try { if (track != null) track.release(); } catch (Exception ignored) {}
    track = null;
    Thread old = thread;
    thread = null;
    if (old != null && old != Thread.currentThread()) old.interrupt();
  }

  private final Runnable ticker = new Runnable() {
    @Override public void run() {
      updateUi();
      handler.postDelayed(this, 250L);
    }
  };

  private void updateUi() {
    if (getVisibility() != VISIBLE) return;
    int available = availableMs();
    int current = Math.min(currentMs(), available);
    boolean compactLive = autoHideAfterNaturalFinish;
    title.setVisibility(compactLive ? GONE : VISIBLE);
    back.setVisibility(compactLive ? GONE : VISIBLE);
    forward.setVisibility(compactLive ? GONE : VISIBLE);
    seek.setVisibility(compactLive ? GONE : VISIBLE);
    currentTime.setVisibility(compactLive ? GONE : VISIBLE);
    remainingTime.setVisibility(compactLive ? GONE : VISIBLE);
    totalTime.setVisibility(compactLive ? GONE : VISIBLE);
    seek.setMax(Math.max(1, available));
    if (!userSeeking) seek.setProgress(current);
    playPause.setText(playing ? R.string.pause : R.string.play);
    int remaining = Math.max(0, available - current);
    currentTime.setText(getContext().getString(R.string.player_current_value, VoicePlayerMath.formatMs(current)));
    remainingTime.setText(getContext().getString(R.string.player_remaining_value, VoicePlayerMath.formatMs(remaining)));
    totalTime.setText(getContext().getString(
        streamOpen ? R.string.player_available_value : R.string.player_total_value,
        VoicePlayerMath.formatMs(available)));
    boolean have = available > 0;
    playPause.setEnabled(have || streamOpen);
    stop.setEnabled(have || streamOpen);
    back.setEnabled(have);
    forward.setEnabled(have);
    seek.setEnabled(have);
  }

  private int bytesToMs(int bytes) { return VoicePlayerMath.bytesToMs(bytes, sampleRate, SAMPLE_WIDTH, CHANNELS); }
  private int msToBytes(int ms) { return VoicePlayerMath.msToBytes(ms, sampleRate, SAMPLE_WIDTH, CHANNELS, maxBytes); }
  private int aligned(int value) { return value - Math.floorMod(value, SAMPLE_WIDTH * CHANNELS); }
  @Override protected void onDetachedFromWindow() {
    handler.removeCallbacks(ticker);
    synchronized (lock) { playing = false; serial++; stopTrackLocked(); }
    super.onDetachedFromWindow();
  }

  private TextView timeValue(Context context, int gravity) {
    TextView value = new TextView(context);
    value.setTextSize(13);
    value.setTypeface(android.graphics.Typeface.MONOSPACE);
    value.setGravity(gravity);
    value.setMinHeight(dp(24));
    value.setGravity(gravity | Gravity.CENTER_VERTICAL);
    return value;
  }

  private MaterialButton button(Context context, int text) {
    MaterialButton b = new MaterialButton(context); b.setText(text); b.setMinHeight(dp(48)); return b;
  }
  private LayoutParams matchWrap() { return new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT); }
  private LayoutParams weighted() { return new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f); }
  private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
