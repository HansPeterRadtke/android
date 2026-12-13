package myapp.app;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.AutomaticGainControl;
import android.media.audiofx.NoiseSuppressor;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import com.hans.android.audio.AudioInputCatalog;
import com.hans.android.audio.AudioInputOption;
import com.hans.android.audio.AudioRouteController;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

public class MainActivity extends Activity {
  private static final String CONVERSATION_PREF_KEY = "conversation_id_v2";
  // The server rejects an older socket while a newer one owns this
  // conversation. Persist every generation before starting its handshake.
  private static final String CONNECTION_GENERATION_PREF_KEY = "voice_connection_generation_v1";
  private static final String HISTORY_PREF_KEY = "history_text_v2";
  private static final String MIC_DEVICE_PREF_KEY = "microphone_device_id_v2";
  private static final String MIC_LABEL_PREF_KEY = "microphone_label_v2";
  private static final String MIC_USER_SELECTED_PREF_KEY = "microphone_user_selected_v2";
  private static final String AUTO_SEND_PREF_KEY = "send_automatically_v3";
  private static final String AUTO_TRANSCRIBE_PREF_KEY = "transcribe_automatically_v1";
  private static final String DRAFT_PREF_KEY = "current_message_v1";
  private static final String TYPED_REQUEST_PREF_KEY = "pending_typed_request_id_v1";
  private static final String TYPED_TEXT_PREF_KEY = "pending_typed_request_text_v1";
  private static final String VOCAB_PREF_KEY = "vocabulary_v1";
  private static final String VOCAB_CONFIGURED_PREF_KEY = "vocabulary_configured_v1";
  private static final String MANUAL_RECORDING_FILE = "voice_unsent_manual.pcm";
  private static final String MANUAL_UPLOAD_ID_PREF_KEY = "manual_upload_id_v1";
  private static final String MANUAL_UPLOAD_SHA_PREF_KEY = "manual_upload_pcm_sha256_v1";
  private static final String MANUAL_REPLACEMENT_PENDING_PREF_KEY =
      "manual_recording_replacement_pending_v1";
  private static final int PERMISSION_REQUEST = 2;
  private static final int CHANNEL_CONFIG_IN = AudioFormat.CHANNEL_IN_MONO;
  private static final int AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT;

  private enum ForegroundMode {
    READY, CONNECTING, VERIFYING, LISTENING, RECORDING_LOCAL, TRANSCRIBING,
    THINKING, BUFFERING, SPEAKING, RECONNECTING, UNAVAILABLE, PERMISSION,
    MICROPHONE_ERROR, AUDIO_OUTPUT_ERROR, REVIEW, FINISHING
  }

  private VoiceAppConfig appConfig;
  private SharedPreferences historyPrefs;
  private Handler mainHandler;
  private OkHttpClient wsClient;
  private ConnectivityManager connectivityManager;
  private ConnectivityManager.NetworkCallback networkCallback;

  private TextView statusView;
  private TextView statusDetailView;
  private TextView componentHealthView;
  private TextView workerView;
  private TextView conversationView;
  private ScrollView conversationScrollView;
  private MaterialButton latestButton;
  private volatile boolean conversationPinnedToLatest = true;
  private volatile boolean conversationScrollInitialized = false;
  private volatile boolean conversationProgrammaticScroll = false;
  private LinearLayout transcriptPanel;
  private LinearLayout replayRow;
  private TextInputEditText draftEdit;
  private MaterialButton sendDraftButton;
  private MaterialButton transcribeButton;
  private MaterialButton playUserButton;
  private MaterialButton playAnswerButton;
  private VoicePcmPlayerView userPlayer;
  private VoicePcmPlayerView assistantPlayer;
  private volatile VoicePcmPlayerView activePcmPlayer;
  private final Object playbackStateLock = new Object();
  private VoicePlaybackTarget activePlaybackTarget;
  private volatile long playbackStopHelloGeneration = -1L;
  private volatile long voiceCatalogHelloGeneration = -1L;
  // Audible completion proofs are retained independently of the active
  // stream. New playback, replay or stopping another stream cannot erase
  // an already completed device playback proof.
  private VoicePlaybackReceiptQueue pendingPlaybackReceipts;
  private String playbackReceiptEndpoint;
  private volatile long playbackReceiptHelloGeneration = -1L;
  private volatile long playbackReceiptProtocolGeneration = -1L;
  private long playbackReceiptSyncSentGeneration = -1L;
  private MaterialButton startButton;
  private MaterialButton settingsButton;
  private MaterialButton diagnosticsButton;

  private final List<AudioInputOption> microphoneInputs = new ArrayList<>();
  private volatile int selectedDeviceId = AudioInputOption.DEFAULT_DEVICE_ID;
  private volatile String currentMicrophoneLabel = "";
  private volatile double currentInputDbfs = -120.0;
  private final AtomicBoolean running = new AtomicBoolean(false);
  private final AtomicBoolean connectionWanted = new AtomicBoolean(false);
  private volatile boolean captureStartPending = false;
  private volatile boolean manualTranscribePending = false;
  // Only a correlated final for the currently retained PCM can authorize
  // cleanup on a later explicit submission acknowledgement.
  private String manualAcknowledgedTurnId = "";
  private String manualAcknowledgedUploadId = "";
  private volatile boolean typedSendPending = false;
  // Every typed Send has a stable identity across connections and app restarts.
  private volatile String pendingTypedRequestId = "";
  private volatile String pendingTypedText = "";
  private volatile boolean stopRequested = false;
  private volatile int nextSeq = 0;
  private volatile long droppedLiveFrames = 0L;
  private volatile long droppedPlaybackChunks = 0L;
  private volatile Thread uplinkThread;
  private volatile VoiceLiveCaptureFence<WebSocket> liveCaptureFence;
  private volatile boolean liveCaptureInterrupted;

  private volatile WebSocket webSocket;
  private final AtomicBoolean wsConnecting = new AtomicBoolean(false);
  private final VoiceConnectionTracker connectionTracker = new VoiceConnectionTracker();
  private boolean durableConnectionGenerationLoaded = false;
  private volatile long reconnectScheduledGeneration = -1L;
  private Runnable reconnectRunnable;
  private Runnable stopTimeoutRunnable;
  private Runnable connectionMonitor;
  private volatile String diagnosticConnectionState = "not connected";
  private volatile boolean audioOutputFailed = false;

  private String conversationId;
  private volatile boolean autoTranscribe = true;
  private volatile boolean autoSend = true;
  private volatile long manualUploadHelloGeneration = -1L;
  private volatile long manualUploadReadyGeneration = -1L;
  private volatile long manualRecoveryHelloGeneration = -1L;
  private volatile long manualRecoveryReadyGeneration = -1L;
  private volatile VoiceManualUploadIdentity.RecoveryOffer manualRecoveryOffer;
  // Consent is memory-only, bound to the exact authenticated socket and PCM.
  private volatile VoiceManualUploadIdentity.RecoveryOffer manualRecoveryAuthorized;
  private volatile String serverVersion = "";
  private volatile String serverAsr = "";
  private volatile String serverTts = "";
  private final ArrayList<String> currentVocabulary = new ArrayList<>();
  private volatile boolean userVocabularyConfigured = false;
  private final Object manualRecordingLock = new Object();
  private final Object manualUploadIdentityLock = new Object();
  // No two uploaders may interleave raw PCM frames for one logical recording.
  private final AtomicBoolean manualUploadInFlight = new AtomicBoolean(false);
  // Capturing is not complete until the selected manual PCM and its storage
  // epoch have both been committed; Start must not race the final UI callback.
  private final AtomicBoolean manualCaptureFinalizationInFlight = new AtomicBoolean(false);
  private final ByteArrayOutputStream manualRecordingBuffer = new ByteArrayOutputStream();
  private volatile boolean manualRecordingAvailable = false;
  private volatile long lastLevelUiMs = 0L;
  private volatile String pendingTurnId = "";
  private volatile boolean speechDraftVisible = false;
  private volatile boolean updatingDraftFromServer = false;
  private volatile boolean userClaimedDraft = false;
  private volatile String latestUserTurnId = "";
  private volatile String latestAssistantTurnId = "";
  private final ConversationTextModel conversationTextModel = new ConversationTextModel();
  private volatile boolean replayUserAvailable = false;
  private volatile boolean replayAssistantAvailable = false;
  private volatile int currentWorkerSequence = 0;
  private volatile ForegroundMode foregroundMode = ForegroundMode.READY;

  private AcousticEchoCanceler aec;
  private NoiseSuppressor noiseSuppressor;
  private AutomaticGainControl agc;
  private final Object diagnosticLock = new Object();
  private String diagnosticText = "";

  private final class LowerControlsLayout extends LinearLayout {
    LowerControlsLayout(Context context) {
      super(context);
      setOrientation(VERTICAL);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
      if (useWideShortLayout()) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        return;
      }
      // LinearLayout may hand wrap-content children an UNSPECIFIED height. Use the
      // real window height instead so the lower controls can never consume the
      // entire phone and erase the conversation viewport.
      int windowHeight = getResources().getDisplayMetrics().heightPixels;
      int cap = Math.max(dp(220), Math.round(windowHeight * 0.52f));
      super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST));
    }
  }

  private final class WindowFractionScrollView extends ScrollView {
    WindowFractionScrollView(Context context) {
      super(context);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
      if (useWideShortLayout()) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        return;
      }
      int available = MeasureSpec.getSize(heightMeasureSpec);
      int minimum = getResources().getDimensionPixelSize(R.dimen.voice_controls_min_height);
      float fraction = getResources().getFraction(R.fraction.voice_controls_max_fraction, 1, 1);
      int cap = available > 0
          ? Math.min(available, Math.max(minimum, Math.round(available * fraction)))
          : minimum;
      super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST));
    }
  }

  @Override protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    appConfig = VoiceAppConfig.from(this);
    mainHandler = new Handler(Looper.getMainLooper());
    historyPrefs = getSharedPreferences("voice_agent_history", MODE_PRIVATE);
    try {
      durableConnectionGenerationLoaded = connectionTracker.restoreGenerationFloor(
          historyPrefs.getLong(CONNECTION_GENERATION_PREF_KEY, 0L));
    } catch (RuntimeException unavailableOrCorruptState) {
      // Never silently reset to an older generation if the private durable
      // value cannot be read. Connection setup will fail shut in this case.
      durableConnectionGenerationLoaded = false;
    }
    selectedDeviceId = historyPrefs.getInt(MIC_DEVICE_PREF_KEY, AudioInputOption.DEFAULT_DEVICE_ID);
    autoTranscribe = historyPrefs.getBoolean(AUTO_TRANSCRIBE_PREF_KEY, true);
    autoSend = VoiceAutomationPolicy.effectiveAutoSend(autoTranscribe, historyPrefs.getBoolean(AUTO_SEND_PREF_KEY, true));
    userVocabularyConfigured = historyPrefs.getBoolean(VOCAB_CONFIGURED_PREF_KEY, false);
    loadLocalVocabulary();
    conversationId = historyPrefs.getString(CONVERSATION_PREF_KEY, "");
    if (conversationId == null || conversationId.isEmpty()) {
      conversationId = "android-v2-" + java.util.UUID.randomUUID();
      historyPrefs.edit().putString(CONVERSATION_PREF_KEY, conversationId).apply();
    }
    playbackReceiptEndpoint = getVoiceWebSocketEndpoint();
    pendingPlaybackReceipts = VoicePlaybackReceiptStore.open(this,
        playbackReceiptEndpoint,conversationId);
    if (!pendingPlaybackReceipts.isAvailable())
      appendDiagnostic("Playback receipt journal unavailable; automatic recovered playback withheld on compatible receivers.");
    wsClient = new OkHttpClient.Builder()
        .connectTimeout(appConfig.connectTimeoutMs, TimeUnit.MILLISECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        // Never follow a redirect with a private bearer credential, even
        // when an upstream proxy claims a different voice endpoint.
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .build();
    connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
    buildScreen();
    // Only a previous explicit Send can persist this ID. Restore exact-text
    // retries, but never automatically submit changed text after a lost ACK.
    pendingTypedRequestId = historyPrefs.getString(TYPED_REQUEST_PREF_KEY, "");
    pendingTypedText = historyPrefs.getString(TYPED_TEXT_PREF_KEY, "");
    if (VoiceTypedRequestPolicy.mayRetry(pendingTypedRequestId,
        pendingTypedText, draftEdit.getText().toString())) {
      // Preserve the durable original request ID, but never show a pending
      // send on a build that lacks even a credential to connect. A future
      // trusted build can resume exactly the same verified operation ID.
      typedSendPending = VoiceCredentialVault.configured(this);
    } else if (!VoiceTypedRequestPolicy.isValidId(pendingTypedRequestId)) {
      forgetPendingTypedRequest();
    }
    registerNetworkObserver();
    refreshPreferredMicrophonePreview();
    startConnectionMonitor();
    restoreManualRecording();
    connectionWanted.set(true);
    if (hasUsableNetwork()) connectWebSocket();
    else updateServiceHealth();
  }

  private boolean useWideShortLayout() {
    android.content.res.Configuration config = getResources().getConfiguration();
    return config.screenWidthDp >= 600 && config.screenWidthDp > config.screenHeightDp;
  }

  private void buildScreen() {
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(14), dp(10), dp(14), dp(10));

    LinearLayout header = new LinearLayout(this);
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout statusStack = new LinearLayout(this);
    statusStack.setOrientation(LinearLayout.VERTICAL);
    statusView = new TextView(this);
    statusView.setId(R.id.voice_status);
    statusView.setTextSize(18);
    statusView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
    statusView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    statusStack.addView(statusView, fullWrap());
    statusDetailView = new TextView(this);
    statusDetailView.setId(R.id.voice_status_detail);
    statusDetailView.setTextSize(13);
    statusDetailView.setPadding(0, dp(1), 0, 0);
    statusStack.addView(statusDetailView, fullWrap());
    header.addView(statusStack, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    settingsButton = new MaterialButton(this);
    settingsButton.setId(R.id.voice_settings);
    settingsButton.setText("");
    settingsButton.setIconResource(android.R.drawable.ic_menu_preferences);
    settingsButton.setContentDescription(getString(R.string.settings));
    settingsButton.setMinHeight(dp(48));
    settingsButton.setMinimumWidth(dp(48));
    LinearLayout.LayoutParams settingsParams = new LinearLayout.LayoutParams(dp(56), dp(48));
    settingsParams.setMarginStart(dp(8));
    header.addView(settingsButton, settingsParams);
    root.addView(header, fullWrap());

    componentHealthView = new TextView(this);
    componentHealthView.setId(R.id.voice_component_health);
    componentHealthView.setTextSize(13);
    componentHealthView.setPadding(0, dp(3), 0, dp(5));
    componentHealthView.setVisibility(View.GONE);
    root.addView(componentHealthView, fullWrap());

    workerView = new TextView(this);
    workerView.setId(R.id.voice_worker_status);
    workerView.setTextSize(14);
    workerView.setPadding(dp(10), dp(6), dp(10), dp(6));
    workerView.setVisibility(View.GONE);
    root.addView(workerView, fullWrap());

    conversationView = new TextView(this);
    conversationView.setId(R.id.voice_conversation);
    conversationView.setTextSize(18);
    conversationView.setTextIsSelectable(true);
    conversationView.setPadding(0, dp(8), 0, dp(8));
    conversationScrollView = new ScrollView(this);
    conversationScrollView.setFillViewport(true);
    conversationScrollView.addView(conversationView, fullWrap());
    conversationScrollView.setOnScrollChangeListener((view, scrollX, scrollY, oldScrollX, oldScrollY) -> {
      if (!conversationProgrammaticScroll) conversationPinnedToLatest = isConversationAtLatest();
      updateLatestButtonVisibility();
    });
    latestButton = new MaterialButton(this);
    latestButton.setId(R.id.voice_latest);
    latestButton.setText(R.string.latest);
    latestButton.setMinHeight(dp(48));
    latestButton.setVisibility(View.GONE);
    latestButton.setOnClickListener(v -> scrollConversationToLatest());
    LinearLayout conversationPanel = new LinearLayout(this);
    conversationPanel.setOrientation(LinearLayout.VERTICAL);
    conversationPanel.addView(conversationScrollView, new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    conversationPanel.addView(latestButton, fullWrap());

    userPlayer = new VoicePcmPlayerView(this, appConfig.sampleRate, appConfig.playerMaxBytes, getString(R.string.user_audio));
    userPlayer.setId(R.id.voice_user_player);
    assistantPlayer = new VoicePcmPlayerView(this, appConfig.sampleRate, appConfig.playerMaxBytes, getString(R.string.assistant_audio));
    assistantPlayer.setId(R.id.voice_assistant_player);
    assistantPlayer.setRemoteStopListener(target -> onPlaybackStopped(target));
    userPlayer.setRemoteStopListener(target -> onPlaybackStopped(target));
    assistantPlayer.setPlaybackCompletedListener(this::ackAssistantPlayback);
    assistantPlayer.setPlaybackFailureListener((liveAssistant, target) -> {
      // Output failure is a playback-only stop, not an agent/capture cancel.
      if (target != null && !stopPlaybackTarget(target, "speaker_output_failed", false)) return;
      audioOutputFailed = true;
      setForegroundMode(ForegroundMode.AUDIO_OUTPUT_ERROR, null);
    });
    userPlayer.setPlaybackFailureListener((ignoredLive, target) -> {
      if (target != null && !stopPlaybackTarget(target, "speaker_output_failed", false)) return;
      audioOutputFailed = true;
      setForegroundMode(ForegroundMode.AUDIO_OUTPUT_ERROR, null);
    });
    LinearLayout audioContext = new LinearLayout(this);
    audioContext.setOrientation(LinearLayout.VERTICAL);
    audioContext.addView(userPlayer, fullWrap());
    audioContext.addView(assistantPlayer, fullWrap());
    WindowFractionScrollView audioScroll = new WindowFractionScrollView(this);
    audioScroll.setFillViewport(false);
    audioScroll.addView(audioContext, fullWrap());

    transcriptPanel = new LinearLayout(this);
    transcriptPanel.setId(R.id.voice_transcript_panel);
    transcriptPanel.setOrientation(LinearLayout.VERTICAL);
    TextInputLayout transcriptInput = new TextInputLayout(this);
    transcriptInput.setHint(R.string.recognized_text);
    draftEdit = new TextInputEditText(transcriptInput.getContext());
    draftEdit.setId(R.id.voice_draft);
    draftEdit.setHint(R.string.transcript_hint);
    draftEdit.setTextSize(17);
    draftEdit.setInputType(InputType.TYPE_CLASS_TEXT
        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
    // Keep the composer line-based instead of mixing line and pixel constraints.
    // Pixel min/max height switches TextView out of line-count mode and made the
    // short-screen editor report/render like a one-line field.
    draftEdit.setMinLines(2);
    draftEdit.setMaxLines(useWideShortLayout() ? 3 : 6);
    transcriptInput.addView(draftEdit, fullWrap());
    draftEdit.addTextChangedListener(new TextWatcher() {
      @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
      @Override public void onTextChanged(CharSequence value, int start, int before, int count) {}
      @Override public void afterTextChanged(Editable editable) {
        historyPrefs.edit().putString(DRAFT_PREF_KEY, editable.toString()).apply();
        if (!updatingDraftFromServer && manualRecoveryOffer != null) {
          boolean wasRecovering = manualRecoveryAuthorized != null;
          // Manual mode normally does not claim live ASR. An explicit edit
          // during recovery is different: preserve the human text even if
          // the server's completed recovery was already on the wire.
          userClaimedDraft = true;
          clearManualRecoveryConsent();
          if (wasRecovering) {
            manualTranscribePending = false;
            sendControl("draft_claim", "user_edited_transcript", -1, 0.0, 0.0);
          }
        }
        if (VoiceDraftClaimPolicy.shouldClaim(
            updatingDraftFromServer, autoTranscribe, speechDraftVisible,
            !pendingTurnId.isEmpty(), userClaimedDraft)) {
          userClaimedDraft = true;
          // Once the user changes recognized speech, the server must not
          // overwrite it or treat later ASR completion as an auto command.
          sendControl("draft_claim", "user_edited_transcript", -1, 0.0, 0.0);
          // The server deliberately discards further microphone frames once
          // this draft is claimed. Stop the capture thread immediately instead
          // of showing a false live-recording indicator or wasting battery.
          if (running.get()) stopSession();
          setForegroundMode(ForegroundMode.REVIEW, getString(R.string.detail_review));
        }
        updateTranscriptPanel();
      }
    });
    transcriptPanel.addView(transcriptInput, fullWrap());

    LinearLayout messageActions = new LinearLayout(this);
    messageActions.setOrientation(LinearLayout.HORIZONTAL);
    messageActions.setGravity(Gravity.CENTER_VERTICAL);
    transcribeButton = new MaterialButton(this);
    transcribeButton.setId(R.id.voice_transcribe);
    transcribeButton.setText(R.string.transcribe);
    transcribeButton.setMinHeight(dp(48));
    startButton = new MaterialButton(this);
    startButton.setId(R.id.voice_start_stop);
    startButton.setText(R.string.start_recording);
    startButton.setMinHeight(dp(48));
    sendDraftButton = new MaterialButton(this);
    sendDraftButton.setId(R.id.voice_send);
    sendDraftButton.setText(R.string.send);
    sendDraftButton.setMinHeight(dp(48));
    if (useWideShortLayout()) {
      transcribeButton.setText(R.string.transcribe_wide);
      for (MaterialButton button : new MaterialButton[] {transcribeButton, startButton, sendDraftButton}) {
        button.setTextSize(12);
        button.setSingleLine(true);
        button.setMaxHeight(dp(56));
      }
    }
    messageActions.addView(transcribeButton, weightedWrap());
    messageActions.addView(startButton, weightedWrap());
    messageActions.addView(sendDraftButton, weightedWrap());
    transcriptPanel.addView(messageActions, fullWrap());

    // Historical replay controls are secondary and live in Settings. Keep no permanent replay row.
    replayRow = null;
    playUserButton = null;
    playAnswerButton = null;

    if (useWideShortLayout()) {
      LinearLayout body = new LinearLayout(this);
      body.setOrientation(LinearLayout.HORIZONTAL);
      body.setBaselineAligned(false);
      LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
      body.addView(conversationPanel, new LinearLayout.LayoutParams(
          0, ViewGroup.LayoutParams.MATCH_PARENT, 3f));

      // Conversation-first landscape hierarchy: the editable current message
      // and its primary actions are pinned and never scroll away. Contextual
      // audio is secondary and scrolls only inside the remaining space above.
      LinearLayout right = new LinearLayout(this);
      right.setOrientation(LinearLayout.VERTICAL);
      LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(
          0, ViewGroup.LayoutParams.MATCH_PARENT, 2f);
      rightParams.setMarginStart(dp(14));
      right.addView(audioScroll, new LinearLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
      right.addView(transcriptPanel, fullWrap());
      body.addView(right, rightParams);
      root.addView(body, bodyParams);
    } else {
      conversationPanel.setMinimumHeight(dp(96));
      root.addView(conversationPanel, new LinearLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
      LowerControlsLayout lowerControls = new LowerControlsLayout(this);
      lowerControls.addView(audioScroll, fullWrap());
      lowerControls.addView(transcriptPanel, fullWrap());
      root.addView(lowerControls, fullWrap());
    }

    customizeVoiceClientScreen(root);
    setContentView(root);
    loadConversationHistory();
    setForegroundMode(ForegroundMode.READY, null);
    draftEdit.setText(historyPrefs.getString(DRAFT_PREF_KEY, ""));
    draftEdit.setSelection(draftEdit.length());
    updateServiceHealth();
    updateTranscriptPanel();

    startButton.setOnClickListener(v -> {
      if (running.get()) stopSession();
      else startSession();
    });
    settingsButton.setOnClickListener(v -> showSettingsDialog());
    sendDraftButton.setOnClickListener(v -> submitDraft());
    transcribeButton.setOnClickListener(v -> onExplicitTranscribeClick());
  }

  private LinearLayout.LayoutParams fullWrap() {
    return new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
  }

  private LinearLayout.LayoutParams weightedWrap() {
    return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
  }

  private void startSession() {
    if (captureStartPending) {
      captureStartPending = false;
      setForegroundMode(ForegroundMode.READY, null);
      return;
    }
    if (!hasRequiredAudioPermissions()) {
      requestMissingAudioPermissions();
      setForegroundMode(ForegroundMode.PERMISSION, null);
      return;
    }
    if (running.get()) return;
    if (autoTranscribe && !connectionTracker.hasHello()) {
      captureStartPending = true;
      connectionWanted.set(true);
      setForegroundMode(ForegroundMode.CONNECTING, getString(R.string.detail_connecting));
      connectWebSocket();
      return;
    }
    beginCaptureNow();
  }

  private void beginCaptureNow() {
    if (autoTranscribe && !connectionTracker.hasHello()) {
      captureStartPending = true;
      return;
    }
    // The voice server intentionally stops microphone acceptance after a
    // human edits an ASR draft. Do not show a misleading "recording" state
    // while all subsequent audio would be silently discarded by that guard.
    if (userClaimedDraft) {
      captureStartPending = false;
      setForegroundMode(ForegroundMode.REVIEW, getString(R.string.detail_review));
      return;
    }
    if (!VoiceManualCaptureEpochPolicy.canReplaceOldRecording(
        manualUploadInFlight.get() || manualCaptureFinalizationInFlight.get())) {
      // Keep the prior PCM and operation ID intact until its uploader or
      // previous capture finalization has released the recording ownership.
      captureStartPending = false;
      setForegroundMode(ForegroundMode.REVIEW,
          "Previous audio is still being saved or uploaded; retry after it finishes.");
      return;
    }
    if (running.get()) return;
    // The old recorder may still be releasing its device or final boundary.
    // Never let its Stop or failure clear the state of a new recording.
    if (uplinkThread != null && uplinkThread.isAlive()) {
      captureStartPending = false;
      setForegroundMode(ForegroundMode.REVIEW, getString(R.string.voice_capture_finishing_previous));
      return;
    }
    final VoiceLiveCaptureFence<WebSocket> newFence;
    synchronized (connectionTracker) {
      long generation = connectionTracker.currentGeneration();
      newFence = autoTranscribe ? VoiceLiveCaptureFence.bind(generation, webSocket,
          connectionTracker.hasHello(generation)) : null;
    }
    if (autoTranscribe && newFence == null) {
      captureStartPending = true;
      connectionWanted.set(true);
      setForegroundMode(ForegroundMode.CONNECTING, getString(R.string.detail_connecting));
      connectWebSocket();
      return;
    }
    if (!running.compareAndSet(false, true)) return;
    liveCaptureFence = newFence;
    captureStartPending = false;
    stopRequested = false;
    nextSeq = 0;
    droppedLiveFrames = 0L;
    if (!autoTranscribe) {
      // This is an explicit NEW recording: it must never reuse the previous
      // recording's operation identity, even if both PCM byte strings match.
      // A failed durable preference update must leave the OLD audio intact.
      if (!manualCaptureFinalizationInFlight.compareAndSet(false, true)) {
        running.set(false);
        setForegroundMode(ForegroundMode.REVIEW, "Previous recording is still finalizing.");
        return;
      }
      // Persist the tombstone in the SAME atomic preference commit as the ID
      // deletion. On crash after this point, a lingering old PCM file must
      // never be restored and assigned a freshly generated upload ID.
      if (!beginNewManualCaptureEpoch()) {
        manualCaptureFinalizationInFlight.set(false);
        running.set(false);
        setForegroundMode(ForegroundMode.UNAVAILABLE,
            "Recording identity storage unavailable; previous audio kept.");
        return;
      }
      // A new explicit capture supersedes the prior locally queued manual
      // retry and prior manual-submit cleanup. Late old-ID ASR finals will be
      // rejected by the recording identity check, not applied to this PCM.
      manualTranscribePending = false;
      clearManualRecoveryConsent();
      manualAcknowledgedTurnId = "";
      manualAcknowledgedUploadId = "";
      synchronized (manualRecordingLock) { manualRecordingBuffer.reset(); }
      manualRecordingAvailable = false;
      deleteManualRecordingFile();
      userPlayer.setStaticPcm(null);
      setForegroundMode(ForegroundMode.RECORDING_LOCAL, null);
    } else {
      setForegroundMode(connectionTracker.isOpen() ? ForegroundMode.VERIFYING : ForegroundMode.CONNECTING, null);
    }
    runOnUiThread(() -> startButton.setText(R.string.stop_recording));
    ensureUplinkThread();
    updateTranscriptPanel();
  }

  private void stopSession() {
    captureStartPending = false;
    if (!running.getAndSet(false)) return;
    runOnUiThread(() -> startButton.setText(R.string.start_recording));
    setForegroundMode(ForegroundMode.FINISHING, null);
  }

  private void connectWebSocket() {
    if (!connectionWanted.get() || wsClient == null || connectionTracker.isOpen() || wsConnecting.get()) return;
    // Endpoint settings recreate this Activity. Never carry a proof from
    // its old endpoint into a handshake during that transition.
    if (!java.util.Objects.equals(playbackReceiptEndpoint,getVoiceWebSocketEndpoint())) return;
    // Unwrap a separately provisioned, non-exportable Keystore-protected
    // credential only for this authenticated handshake. Never store it in an
    // APK, history, URL or logging. Corrupt/missing device storage fails shut.
    String privateBearer = VoiceCredentialVault.read(this);
    // The current server requires a private bearer on every WebSocket
    // handshake. A missing credential is a permanent configuration error,
    // not an outage to retry indefinitely or to put in a query string.
    if (!VoiceWebSocketAuth.configured(privateBearer)) {
      connectionWanted.set(false);
      captureStartPending = false;
      typedSendPending = false;
      setForegroundMode(ForegroundMode.UNAVAILABLE, getString(R.string.voice_auth_missing));
      appendDiagnostic("Voice service credential unavailable; WebSocket not attempted.");
      // An offline typed request may have been waiting for network recovery.
      // Without a private credential it was never sent, so keep it editable.
      updateTranscriptPanel();
      return;
    }
    if (!durableConnectionGenerationLoaded) {
      connectionWanted.set(false);
      captureStartPending = false;
      typedSendPending = false;
      setForegroundMode(ForegroundMode.UNAVAILABLE, "Voice reconnection state is unavailable.");
      appendDiagnostic("Voice connection generation unavailable; no network connection attempted.");
      updateTranscriptPanel();
      return;
    }
    long generation = connectionTracker.beginConnectDurably(next ->
        historyPrefs.edit().putLong(CONNECTION_GENERATION_PREF_KEY, next).commit());
    if (generation < 0L) {
      // A failed disk write must never turn into a duplicate/older handshake.
      // Leave any previously accepted socket and its durable draft unchanged.
      connectionWanted.set(false);
      captureStartPending = false;
      typedSendPending = false;
      setForegroundMode(ForegroundMode.UNAVAILABLE, "Voice reconnection state could not be saved.");
      appendDiagnostic("Voice connection generation not saved; no network connection attempted.");
      updateTranscriptPanel();
      return;
    }
    reconnectScheduledGeneration = -1L;
    // No capability learned on a previous socket is valid on this one.
    voiceCatalogHelloGeneration = -1L;
    manualUploadHelloGeneration = -1L;
    manualUploadReadyGeneration = -1L;
    manualRecoveryHelloGeneration = -1L;
    manualRecoveryReadyGeneration = -1L;
    if (manualRecoveryAuthorized != null) manualTranscribePending = false;
    clearManualRecoveryConsent();
    wsConnecting.set(true);
    WebSocket previous = webSocket;
    webSocket = null;
    if (previous != null) previous.cancel();
    setForegroundMode(ForegroundMode.CONNECTING, null);
    try {
      String url = playbackReceiptEndpoint
          + "?conversation=" + enc(conversationId)
          + "&generation=" + generation + "&playback_receipt_protocol=1";
      WebSocket candidate = wsClient.newWebSocket(
          authorizeVoiceWebSocket(url, privateBearer),
          new VoiceWebSocketListener(generation));
      synchronized (connectionTracker) {
        if (connectionTracker.isActiveAttempt(generation)) webSocket = candidate;
        else candidate.cancel();
      }
    } catch (Exception failure) {
      wsConnecting.set(false);
      connectionTracker.onClosed(generation);
      appendDiagnostic("Connect failed: " + failure.getClass().getSimpleName());
      scheduleReconnect(generation, false);
    }
  }

  private void scheduleReconnect(long failedGeneration, boolean immediate) {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      mainHandler.post(() -> scheduleReconnect(failedGeneration, immediate));
      return;
    }
    if (isDestroyed() || !connectionWanted.get() || !connectionTracker.owns(failedGeneration)) return;
    if (reconnectScheduledGeneration == failedGeneration && reconnectRunnable != null) {
      if (!immediate) return;
      mainHandler.removeCallbacks(reconnectRunnable);
      reconnectScheduledGeneration = -1L;
    }
    reconnectScheduledGeneration = failedGeneration;
    int attempt = connectionTracker.nextReconnectAttempt(appConfig.reconnectMaxExponent);
    long jitter = appConfig.reconnectJitterMs <= 0
        ? 0L
        : ThreadLocalRandom.current().nextLong(appConfig.reconnectJitterMs + 1L);
    long delay = immediate ? 0L : ConnectionPolicy.reconnectDelayMs(
        attempt,
        appConfig.reconnectBaseMs,
        appConfig.reconnectMaxMs,
        appConfig.reconnectMaxExponent,
        appConfig.reconnectJitterMs,
        jitter);
    setForegroundMode(
        ForegroundMode.RECONNECTING,
        hasUsableNetwork() ? reconnectDetail() : getString(R.string.detail_unavailable));
    if (reconnectRunnable != null) mainHandler.removeCallbacks(reconnectRunnable);
    reconnectRunnable = () -> {
      if (!connectionWanted.get() || !connectionTracker.owns(failedGeneration)) return;
      reconnectScheduledGeneration = -1L;
      connectWebSocket();
    };
    mainHandler.postDelayed(reconnectRunnable, delay);
  }

  private void invalidateCurrentConnection(String reason) {
    final long generation;
    final WebSocket socket;
    synchronized (connectionTracker) {
      generation = connectionTracker.currentGeneration();
      socket = webSocket;
      webSocket = null;
      wsConnecting.set(false);
      connectionTracker.onClosed(generation);
    }
    appendDiagnostic("Connection replaced: " + reason);
    if (socket != null) socket.cancel();
    if (connectionWanted.get()) scheduleReconnect(generation, false);
  }

  private void closeCurrentSocket(String reason, boolean finalClose) {
    final long generation;
    final WebSocket socket;
    synchronized (connectionTracker) {
      generation = connectionTracker.currentGeneration();
      socket = webSocket;
      webSocket = null;
      wsConnecting.set(false);
      connectionTracker.onClosed(generation);
    }
    if (reconnectRunnable != null) mainHandler.removeCallbacks(reconnectRunnable);
    reconnectScheduledGeneration = -1L;
    if (socket != null) {
      try {
        if (finalClose) socket.close(1000, reason);
        else socket.cancel();
      } catch (Exception ignored) {}
    }
    updateServiceHealth();
    if (!connectionWanted.get()) setForegroundMode(ForegroundMode.READY, null);
  }

  private final class VoiceWebSocketListener extends WebSocketListener {
    private final long generation;

    VoiceWebSocketListener(long generation) {
      this.generation = generation;
    }

    private boolean current(WebSocket socket) {
      boolean owns = connectionTracker.owns(generation);
      if (!owns) socket.cancel();
      return owns;
    }

    @Override public void onOpen(WebSocket socket, Response response) {
      synchronized (connectionTracker) {
        if (!current(socket) || !connectionTracker.onOpen(generation, System.currentTimeMillis())) {
          socket.cancel();
          return;
        }
        webSocket = socket;
        wsConnecting.set(false);
        // Configure the fail-closed manual sending preference before PCM.
        sendClientState();
      }
      appendDiagnostic("WebSocket connected; awaiting verified conversation handshake.");
      runOnUiThread(() -> {
        if (!connectionTracker.isOpenGeneration(generation) || isDestroyed()) return;
        if (running.get()) setForegroundMode(ForegroundMode.VERIFYING, null);
        else if (!connectionTracker.hasHello(generation))
          setForegroundMode(ForegroundMode.CONNECTING, null);
        updateServiceHealth();
      });
    }

    @Override public void onMessage(WebSocket socket, String text) {
      if (!current(socket) || !connectionTracker.isOpenGeneration(generation)) return;
      handleWsJson(text, generation);
    }

    @Override public void onMessage(WebSocket socket, ByteString bytes) {
      if (!current(socket) || !connectionTracker.hasHello(generation)) return;
      handleWsAudio(bytes.toByteArray(), generation);
    }

    @Override public void onClosing(WebSocket socket, int code, String reason) {
      if (current(socket)) socket.close(code, reason);
    }

    @Override public void onClosed(WebSocket socket, int code, String reason) {
      finishConnection(socket, "WebSocket closed: " + code + " " + reason);
    }

    @Override public void onFailure(WebSocket socket, Throwable failure, Response response) {
      finishConnection(socket, "WebSocket failure: " + failure.getClass().getSimpleName());
    }

    private void finishConnection(WebSocket socket, String diagnostic) {
      synchronized (connectionTracker) {
        if (!connectionTracker.onClosed(generation)) return;
        if (webSocket == socket) webSocket = null;
        wsConnecting.set(false);
      }
      appendDiagnostic(diagnostic);
      runOnUiThread(() -> {
        if (isDestroyed() || !connectionTracker.owns(generation)) return;
        schedulePendingTypedRetry();
        updateServiceHealth();
        if (connectionWanted.get()) scheduleReconnect(generation, false);
        else setForegroundMode(ForegroundMode.READY, null);
      });
    }
  }

  private void handleWsJson(String text, long listenerGeneration) {
    try {
      JSONObject obj = new JSONObject(text);
      String type = obj.optString("type", "");
      String event = obj.optString("event", "");
      if ("hello".equals(type)) {
        acceptServerHello(obj, listenerGeneration);
        return;
      }
      if (!connectionTracker.hasHello(listenerGeneration)) return;
      // Serialize shared editor/UI state and recheck ownership after queuing.
      if ("history".equals(type) || "manual_upload_ready".equals(type)
          || "state".equals(type) || "asr".equals(type)
          || "turn".equals(type) || "error".equals(type)
          || "voice".equals(type) || "voice_catalog".equals(type)) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
          runOnUiThread(() -> {
            if (connectionTracker.hasHello(listenerGeneration))
              handleWsJson(text, listenerGeneration);
          });
          return;
        }
        if (!connectionTracker.hasHello(listenerGeneration)) return;
      }
      if ("heartbeat".equals(type)) {
        // Legacy heartbeats are bound to the exact authenticated socket.
        // If a newer server includes a generation, it must also match.
        if (obj.has("connection_generation") && !VoiceConnectionTracker.matchesGeneration(
            obj.opt("connection_generation"), listenerGeneration)) return;
        if (connectionTracker.acceptHealthHeartbeat(listenerGeneration,
            System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime(),
            parseComponentHealth(obj.optJSONObject("components")))) updateServiceHealth();
        return;
      }
      if ("media_ack".equals(type)) {
        if (!VoiceConnectionTracker.matchesGeneration(
            obj.opt("connection_generation"), listenerGeneration)) return;
        if (connectionTracker.onMediaAck(listenerGeneration, System.currentTimeMillis())) {
          diagnosticConnectionState = "live; media confirmed";
          if (running.get() && (foregroundMode == ForegroundMode.VERIFYING
              || foregroundMode == ForegroundMode.CONNECTING
              || foregroundMode == ForegroundMode.RECONNECTING)) {
            setForegroundMode(ForegroundMode.LISTENING, null);
          }
          // Confirming microphone transport is not authorization to send a draft.
          updateTranscriptPanel();
        }
        return;
      }
      if ("manual_upload_ready".equals(type)) {
        if (manualUploadHelloGeneration != listenerGeneration
            || !VoiceConnectionTracker.matchesGeneration(
                obj.opt("connection_generation"), listenerGeneration)
            || !VoiceManualUploadIdentity.supportsWholeRecordingProtocol(
                obj.opt("manual_upload_protocol"),obj.opt("manual_upload_completion_protocol"))) {
          if (manualTranscribePending) holdManualUploadForCompatibilityReview();
          return;
        }
        manualUploadReadyGeneration = listenerGeneration;
        manualRecoveryReadyGeneration = manualRecoveryHelloGeneration == listenerGeneration
            && VoiceManualUploadIdentity.supportsRecoveryProtocol(obj.opt("manual_recovery_protocol"))
            ? listenerGeneration : -1L;
        if (manualTranscribePending) transcribeManualRecording();
      } else if ("playback_stop_ack".equals(type)) {
        // Correlated stop receipts never cancel whatever is playing now.
        if (!"stopped".equals(obj.optString("status")))
          appendDiagnostic("Remote playback stop was not confirmed: " + obj.optString("status"));
      } else if ("playback_receipt_sync_ack".equals(type)) {
        if (!connectionTracker.owns(listenerGeneration)
            || playbackReceiptProtocolGeneration != listenerGeneration
            || obj.optLong("connection_generation",-1L) != listenerGeneration) return;
        if (!"reconciled".equals(obj.optString("status"))) {
          showReceiptJournalWarning("Remote receipt reconciliation unavailable; recovered playback withheld.");
          return;
        }
        JSONArray receipts = obj.optJSONArray("receipts");
        if (receipts != null && receipts.length() <= VoicePlaybackReceiptQueue.DEFAULT_LIMIT) {
          for (int i=0;i<receipts.length();i++) {
            JSONObject row = receipts.optJSONObject(i);
            if (row != null) applyPlaybackDisposition(row);
          }
        }
      } else if ("playback_receipt_rejected".equals(type)) {
        if (connectionTracker.owns(listenerGeneration)
            && playbackReceiptProtocolGeneration == listenerGeneration)
          applyPlaybackDisposition(obj);
      } else if ("playback_ack".equals(type)) {
        if (connectionTracker.owns(listenerGeneration)
            && playbackReceiptHelloGeneration == listenerGeneration
            && pendingPlaybackReceipts.confirm(obj.opt("turn_id"),
                obj.opt("stream_id"), obj.opt("generation")))
          appendDiagnostic("Assistant playback receipt confirmed by server.");
        if (!pendingPlaybackReceipts.isAvailable())
          showReceiptJournalWarning("Playback receipt storage failed; proof retained for recovery.");
      } else if ("history".equals(type)) {
        replaceConversationHistory(obj.optJSONArray("turns"), listenerGeneration);
      } else if ("state".equals(type)) {
        String state = obj.optString("state", "");
        if ("thinking".equals(state)) setForegroundMode(ForegroundMode.THINKING, null);
        else if ("awaiting_send".equals(state)) {
          String stateTurn = obj.optString("turn_id", pendingTurnId);
          // An uncorrelated state notice must not attach a different turn
          // to the retained local manual recording.
          if (manualRecordingRelevant() && !stateTurn.equals(pendingTurnId)) return;
          pendingTurnId = stateTurn;
          String reason = obj.optString("reason", "");
          String explanation = VoiceReviewSafetyPolicy.isIncompleteRecognitionReason(reason)
              ? getString(R.string.voice_incomplete_recognition_review_required)
              : VoiceReviewSafetyPolicy.isUnverifiedSpeakerReason(reason)
                  ? getString(R.string.voice_speaker_review_required)
              : VoiceReviewSafetyPolicy.isUnavailableClassifierReason(reason)
                  ? getString(R.string.voice_classifier_review_required)
                  : VoiceReviewSafetyPolicy.isRestoredDraftReason(reason)
                      ? getString(R.string.voice_restored_review_required) : null;
          setForegroundMode(ForegroundMode.REVIEW, explanation);
          updateTranscriptPanel();
        } else if ("listening".equals(state)) {
          if (pendingTurnId.isEmpty()) showListeningState();
        }
      } else if ("asr".equals(type)) {
        connectionTracker.onMediaAck(listenerGeneration, System.currentTimeMillis());
        String heard = obj.optString("text", "").trim();
        if ("partial".equals(event)) {
          if (!manualRecordingRelevant() && !heard.isEmpty() && pendingTurnId.isEmpty()) {
            speechDraftVisible = true;
            if (!userClaimedDraft) setDraftText(heard, true);
          }
        } else if ("final".equals(event)) {
          // Newer receivers bind manual ASR acknowledgements to the exact
          // PCM upload identity. Ignore a stale prior recording's final reply
          // when a different recording is retained or retrying locally.
          String serverUploadId = obj.optString("manual_upload_id", "");
          String serverUploadSha = obj.optString("manual_audio_sha256", "");
          boolean manualRelevant = manualRecordingRelevant();
          if (!VoiceManualUploadIdentity.matchesWholeRecordingFinal(
              historyPrefs.getString(MANUAL_UPLOAD_ID_PREF_KEY, ""),
              historyPrefs.getString(MANUAL_UPLOAD_SHA_PREF_KEY, ""),
              serverUploadId, serverUploadSha, manualRelevant,
              obj.opt("manual_asr_complete"),obj.opt("turn_id"))) {
            appendDiagnostic("Unbound or stale manual transcription acknowledgement withheld.");
            // A missing identity is a protocol failure for the current upload,
            // not permission to retry or clear the original recording.
            if (manualTranscribePending && VoiceManualUploadIdentity.rejectedFinalRequiresReview(
                historyPrefs.getString(MANUAL_UPLOAD_ID_PREF_KEY, ""), serverUploadId)) {
              manualTranscribePending = false;
              setForegroundMode(ForegroundMode.REVIEW,
                  getString(R.string.voice_manual_upload_unbound));
              updateTranscriptPanel();
            }
            return;
          }
          VoiceManualUploadIdentity.RecoveryOffer recovery = manualRecoveryAuthorized;
          if (recovery != null && !recovery.turn.equals(obj.opt("manual_recovery_origin_turn_id"))) {
            manualTranscribePending = false;
            manualRecoveryAuthorized = null;
            setForegroundMode(ForegroundMode.REVIEW, getString(R.string.voice_manual_recovery_stale));
            updateTranscriptPanel();
            return;
          }
          pendingTurnId = obj.optString("turn_id", "");
          latestUserTurnId = pendingTurnId;
          replayUserAvailable = obj.optBoolean("has_user_audio", false);
          speechDraftVisible = !heard.isEmpty() || !pendingTurnId.isEmpty();
          if (manualRelevant && !serverUploadId.isEmpty()) {
            manualAcknowledgedTurnId = pendingTurnId;
            manualAcknowledgedUploadId = serverUploadId;
            manualTranscribePending = false;
            clearManualRecoveryConsent();
          }
          if (!userClaimedDraft) setDraftText(heard, true);
          updateReplayRow();
          boolean restored = obj.optBoolean("restored", false);
          boolean incomplete = VoiceReviewSafetyPolicy.isIncompleteRecognition(obj.opt("asr_incomplete"));
          if (incomplete || !autoSend || restored) setForegroundMode(ForegroundMode.REVIEW,
              incomplete ? getString(R.string.voice_incomplete_recognition_review_required)
                  : restored ? getString(R.string.voice_restored_review_required) : null);
          updateTranscriptPanel();
        }
      } else if ("turn".equals(type) && "submitted".equals(event)) {
        String submitted = obj.optString("text", "").trim();
        String turnId = obj.optString("turn_id", "");
        if (!submitted.isEmpty()) {
          conversationTextModel.confirmUser(turnId, submitted);
          persistAndRenderConversation();
        }
        boolean ackForSpeech = !pendingTurnId.isEmpty() && pendingTurnId.equals(turnId);
        boolean ackForTyped = VoiceTypedRequestPolicy.matchesAck(
            pendingTypedRequestId, pendingTypedText, turnId, submitted);
        if (ackForSpeech) pendingTurnId = "";
        if (ackForTyped) forgetPendingTypedRequest();
        if (ackForSpeech || ackForTyped) {
          typedSendPending = false;
          // Recheck on the UI thread: a new edit might arrive while the
          // server ACK is waiting in Android's event queue.
          clearDraftIfMatches(submitted);
          if (ackForSpeech && VoiceManualUploadIdentity.mayClearAcknowledgedRecording(
              manualAcknowledgedTurnId, turnId, manualAcknowledgedUploadId,
              historyPrefs.getString(MANUAL_UPLOAD_ID_PREF_KEY, ""),
              manualRecordingAvailable, running.get() || manualCaptureFinalizationInFlight.get()
                  || manualUploadInFlight.get())) {
            clearManualRecording();
          }
          // A typed or different speech receipt cannot erase saved PCM or
          // cancel a separate manual transcription.
          setForegroundMode(ForegroundMode.THINKING, null);
        }
        updateTranscriptPanel();
      } else if ("assistant".equals(type)) {
        String reply = obj.optString("text", "").trim();
        String turnId = obj.optString("turn_id", "");
        if ("draft".equals(event) || "partial".equals(event)) {
          if (!reply.isEmpty()) {
            conversationTextModel.setLiveAssistant(turnId, reply);
            renderConversationText();
          }
        } else if ("final".equals(event)) {
          if (!turnId.isEmpty()) latestAssistantTurnId = turnId;
          replayAssistantAvailable = obj.optBoolean("has_assistant_audio", true);
          if (!reply.isEmpty()) {
            conversationTextModel.confirmAssistant(turnId, reply);
            persistAndRenderConversation();
          }
          updateReplayRow();
        }
      } else if ("audio".equals(type)) {
        if ("start".equals(event)) beginStreamingPlayback(obj, listenerGeneration);
        else if ("end".equals(event)) markPlaybackRemoteEnded(obj, listenerGeneration);
        else if ("cancel".equals(event)) {
          synchronized (playbackStateLock) {
            if (activePlaybackTarget != null) {
              String stream = obj.optString("stream_id", "");
              if (activePlaybackTarget.connectionGeneration != listenerGeneration
                  || (!stream.isEmpty() && !stream.equals(activePlaybackTarget.streamId))) return;
            }
            stopPlaybackLocal("server_cancel");
          }
          conversationTextModel.clearLiveAssistant();
          renderConversationText();
        }
      } else if ("replay".equals(type)) {
        if ("start".equals(event)) beginStreamingPlayback(obj, listenerGeneration);
        else if ("end".equals(event)) markPlaybackRemoteEnded(obj, listenerGeneration);
      } else if ("vocabulary".equals(type)) {
        JSONArray terms = obj.optJSONArray("terms");
        if (terms != null) {
          currentVocabulary.clear();
          for (int i = 0; i < terms.length(); i++) {
            String term = terms.optString(i, "").trim();
            if (!term.isEmpty()) currentVocabulary.add(term);
          }
          saveLocalVocabulary(userVocabularyConfigured);
        }
      } else if ("worker".equals(type)) {
        handleWorkerEvent(obj);
      } else if ("voice_catalog".equals(type)) {
        if (voiceCatalogConnectionGeneration() == listenerGeneration)
          onVoiceClientCatalog(obj, listenerGeneration);
      } else if ("voice".equals(type)) {
        // This is the paired server's CONFIGURATION receipt, not acoustic
        // evidence that a specific voice was heard. Keep it nonfatal and
        // never treat a requested voice ID as model authority.
        if ("selection".equals(obj.optString("event", ""))
            && obj.opt("supported") instanceof Boolean) {
          onVoiceClientVoiceStatus(obj.optBoolean("supported", false),
              obj.optString("configured_voice_id", ""));
        }
      } else if ("error".equals(type)) {
        String stage = obj.optString("stage", "");
        String message = obj.optString("message", "");
        if ("replay".equals(stage)) {
          // A historical-media refusal is not an ASR, reply or connection
          // failure. Keep the current player, foreground and draft intact.
          showReplayNotice(VoiceReplayPolicy.errorNotice(message));
          appendDiagnostic("Replay refused: " + message);
          return;
        }
        if ("upload".equals(stage) && VoiceManualUploadIdentity.wholeRecordingFailure(message)) {
          if (!manualRecordingRelevant() || !VoiceManualUploadIdentity.matchesServerFinalIdentity(
              historyPrefs.getString(MANUAL_UPLOAD_ID_PREF_KEY, ""),
              historyPrefs.getString(MANUAL_UPLOAD_SHA_PREF_KEY, ""),
              obj.optString("manual_upload_id", ""),obj.optString("manual_audio_sha256", ""),true)) {
            return; // A stale or unbound failure cannot cancel a different upload.
          }
          manualTranscribePending = false;
          manualRecoveryAuthorized = null;
          if ("manual_upload_completion_unverified".equals(message)) {
            manualRecoveryOffer = VoiceManualUploadIdentity.RecoveryOffer.from(listenerGeneration,
                historyPrefs.getString(MANUAL_UPLOAD_ID_PREF_KEY, ""),
                historyPrefs.getString(MANUAL_UPLOAD_SHA_PREF_KEY, ""),
                obj.optString("manual_upload_id", ""),obj.optString("manual_audio_sha256", ""),
                obj.opt("turn_id"),manualRecoveryReady(listenerGeneration));
          }
          if (pendingTurnId.equals(manualAcknowledgedTurnId)) pendingTurnId = "";
          manualAcknowledgedTurnId = "";
          manualAcknowledgedUploadId = "";
          // Keep the exact local PCM and persisted identity. Explicit retry
          // can reuse it; a failed chunk is not a completion or a new intent.
          setForegroundMode(ForegroundMode.REVIEW,
              getString("manual_upload_completion_unverified".equals(message)
                  ? R.string.voice_manual_completion_unverified
                  : R.string.voice_manual_transcription_incomplete));
          appendDiagnostic("Whole recording not confirmed: " + message);
          updateTranscriptPanel();
          return;
        }
        if ("upload".equals(stage) && ("manual_upload_id_conflict".equals(message)
            || "manual_upload_identity_invalid".equals(message)
            || "manual_audio_hash_mismatch".equals(message)
            || "manual_recording_too_large".equals(message))) {
          // A conflict is not a temporary network outage. Keep the captured
          // audio and require the user to review rather than automatically
          // making a new request ID or looping on reconnect.
          manualTranscribePending = false;
          clearManualRecoveryConsent();
          setForegroundMode(ForegroundMode.REVIEW,
              "Saved recording retained; manual upload identity needs review.");
          appendDiagnostic("Server rejected manual upload identity: " + message);
          updateTranscriptPanel();
          return;
        }
        connectionTracker.markDependencyFailure(listenerGeneration, stage);
        updateServiceHealth();
        if ("stt".equals(stage) || "tts".equals(stage)) {
          setForegroundMode(ForegroundMode.READY, getString(R.string.health_strip_text_only));
        } else {
          setForegroundMode(ForegroundMode.UNAVAILABLE, getString(R.string.server_error));
        }
        appendDiagnostic("Server error: " + obj.optString("message", "error"));
      }
    } catch (Exception failure) {
      appendDiagnostic("Invalid server message: " + failure.getClass().getSimpleName());
    }
  }

  private void acceptServerHello(JSONObject obj, long listenerGeneration) {
    synchronized (connectionTracker) {
      if (!connectionTracker.acceptHello(listenerGeneration,
        obj.opt("connection_generation"), obj.opt("conversation_id"), conversationId,
        android.os.SystemClock.elapsedRealtime(),
        parseComponentHealth(obj.optJSONObject("components")))) {
      // Do not reopen, resend, or adopt capabilities from an invalid hello.
      // An already accepted duplicate hello is harmless and ignored.
      appendDiagnostic("Ignored unbound or duplicate server hello.");
      updateServiceHealth();
      return;
    }
    voiceCatalogHelloGeneration = Integer.valueOf(1).equals(obj.opt("voice_catalog_protocol"))
        ? listenerGeneration : -1L;
    playbackReceiptHelloGeneration = listenerGeneration;
    playbackReceiptProtocolGeneration = Integer.valueOf(1).equals(obj.opt("playback_receipt_protocol"))
        ? listenerGeneration : -1L;
    playbackStopHelloGeneration = VoicePlaybackTarget.supportsStopProtocol(obj.opt("playback_stop_protocol"))
        ? listenerGeneration : -1L;
    manualUploadReadyGeneration = -1L;
    manualUploadHelloGeneration = VoiceManualUploadIdentity.supportsWholeRecordingProtocol(
        obj.opt("manual_upload_protocol"),obj.opt("manual_upload_completion_protocol"))
        ? listenerGeneration : -1L;
    manualRecoveryHelloGeneration = manualUploadHelloGeneration == listenerGeneration
        && VoiceManualUploadIdentity.supportsRecoveryProtocol(obj.opt("manual_recovery_protocol"))
        ? listenerGeneration : -1L;
    manualRecoveryReadyGeneration = -1L;
    serverVersion = obj.optString("version", "");
    serverAsr = obj.optString("asr", "");
    serverTts = obj.optString("tts", "");
    }
    appendDiagnostic("Server handshake verified.");
    runOnUiThread(() -> {
      if (isDestroyed() || !connectionTracker.hasHello(listenerGeneration)) return;
      JSONArray vocab = obj.optJSONArray("vocabulary");
      if (!userVocabularyConfigured && vocab != null) {
        currentVocabulary.clear();
        for (int i = 0; i < vocab.length(); i++) {
          String term = vocab.optString(i, "").trim();
          if (!term.isEmpty()) currentVocabulary.add(term);
        }
        saveLocalVocabulary(false);
      } else if (userVocabularyConfigured) {
        sendVocabulary();
      }
      updateServiceHealth();
      sendPendingPlaybackReceipts();
      if (typedSendPending) retryPersistedTypedDraft();
      if (manualTranscribePending && manualUploadHelloGeneration != listenerGeneration)
        holdManualUploadForCompatibilityReview();
      if (captureStartPending && connectionWanted.get()) beginCaptureNow();
      else if (running.get()) ensureUplinkThread();
      if (!running.get() && foregroundMode != ForegroundMode.THINKING
          && foregroundMode != ForegroundMode.REVIEW && !manualTranscribePending)
        setForegroundMode(ForegroundMode.READY, getString(R.string.detail_ready_text));
    });
  }

  // Shared transport extension points; Android03 behavior is unchanged.
  protected void customizeVoiceClientScreen(LinearLayout root) {}
  protected void customizeVoiceClientState(JSONObject message) throws Exception {}
  protected void onVoiceClientStatus(String state) {}
  protected void onVoiceClientVoiceStatus(boolean supported, String configuredVoiceId) {}
  protected void onVoiceClientCatalog(JSONObject receipt, long generation) {}
  protected void onVoiceClientConnectionChanged() {}
  protected final long authenticatedVoiceGeneration() {
    synchronized (connectionTracker) {
      long current = connectionTracker.currentGeneration();
      return connectionTracker.hasHello(current) ? current : -1L;
    }
  }
  protected final long voiceCatalogConnectionGeneration() {
    synchronized (connectionTracker) {
      long current = authenticatedVoiceGeneration();
      return current > 0 && voiceCatalogHelloGeneration == current ? current : -1L;
    }
  }
  protected final boolean requestVoiceCatalog(long generation, String requestId) {
    if (requestId == null || !requestId.matches("[0-9a-f]{32}")) return false;
    synchronized (connectionTracker) {
      WebSocket socket = webSocket;
      if (socket == null || generation <= 0 || voiceCatalogConnectionGeneration() != generation)
        return false;
      try {
        JSONObject query = new JSONObject();
        query.put("type","voice_catalog");
        query.put("voice_catalog_protocol",1);
        query.put("connection_generation",generation);
        query.put("request_id",requestId);
        return socket.send(query.toString());
      } catch (Exception failure) {
        appendDiagnostic("Voice catalog query failed: " + failure.getClass().getSimpleName());
        return false;
      }
    }
  }
  protected boolean isVoiceClientSessionActive() { return running.get(); }
  protected final void showVoiceClientPairingStatus(String title, String explanation) {
    runOnUiThread(() -> setPrimaryStatus(title, explanation));
  }
  protected final void reconnectVoiceClientAfterProvisioning() {
    // The base client fails closed and disables retries without a bearer.
    // Device pairing re-enables connection only after Android Keystore
    // confirms that a protected credential has actually been saved.
    if (!VoiceCredentialVault.configured(this)) return;
    connectionWanted.set(true);
    if (hasUsableNetwork()) connectWebSocket();
    else updateServiceHealth();
    updateTranscriptPanel();
  }
  protected String getVoiceWebSocketEndpoint() { return appConfig.websocketUrl; }
  protected String getVoiceHealthEndpoint() { return appConfig.healthUrl; }
  protected Request authorizeVoiceWebSocket(String url, String bearer) {
    return VoiceWebSocketAuth.request(url, bearer);
  }

  private void sendClientState() {
    WebSocket socket = webSocket;
    if (socket == null || !connectionTracker.isOpen()) return;
    try {
      JSONObject state = new JSONObject();
      state.put("type", "client_state");
      state.put("build", buildLabel());
      state.put("conversation", conversationId);
      state.put("auto_send", VoiceAutomationPolicy.effectiveAutoSend(autoTranscribe, autoSend));
      // The server must distinguish a fresh OFF -> ON microphone decision
      // from stale binary frames after a cancelled manual recording.
      state.put("auto_transcribe", autoTranscribe);
      state.put("draft_claimed", userClaimedDraft);
      state.put("playback_stop_protocol", VoicePlaybackTarget.STOP_PROTOCOL);
      customizeVoiceClientState(state);
      socket.send(state.toString());
    } catch (Exception failure) {
      appendDiagnostic("Client state failed: " + failure.getClass().getSimpleName());
    }
  }

  private void sendControl(String type, String reason, int seq, double rms, double ratio) {
    WebSocket socket = webSocket;
    if (socket == null || !connectionTracker.isOpen()) return;
    try {
      JSONObject obj = new JSONObject();
      obj.put("type", type);
      if (reason != null) obj.put("reason", reason);
      if (seq >= 0) obj.put("seq", seq);
      if (rms > 0) obj.put("rms", rms);
      if (ratio > 0) obj.put("ratio", ratio);
      socket.send(obj.toString());
    } catch (Exception failure) {
      appendDiagnostic("Control send failed: " + failure.getClass().getSimpleName());
    }
  }

  private boolean sendAudioFrame(VoiceLiveCaptureFence<WebSocket> capture, byte[] pcm, int len) {
    synchronized (connectionTracker) {
      long generation = connectionTracker.currentGeneration();
      return capture.enqueueFrame(generation,webSocket,connectionTracker.hasHello(generation),
          len,appConfig.maxQueuedAudioBytes,capture.socket::queueSize,
          () -> capture.socket.send(ByteString.of(pcm,0,len)));
    }
  }

  private boolean finishLiveCapture(VoiceLiveCaptureFence<WebSocket> capture) throws Exception {
    JSONObject boundary = new JSONObject();
    boundary.put("type","end_utterance");
    boundary.put("reason","capture_stopped");
    boundary.put("seq",nextSeq);
    synchronized (connectionTracker) {
      long generation = connectionTracker.currentGeneration();
      return capture.finish(generation,webSocket,connectionTracker.hasHello(generation),
          () -> capture.socket.send(boundary.toString()));
    }
  }

  private void interruptLiveCapture(VoiceLiveCaptureFence<WebSocket> capture, String reason) {
    if (liveCaptureFence != capture) return;
    capture.interrupt();
    running.set(false);
    captureStartPending = false;
    liveCaptureInterrupted = true;
    boolean closeOwned = false;
    synchronized (connectionTracker) {
      long generation = connectionTracker.currentGeneration();
      if (capture.ownsTransport(generation,webSocket)) {
        // Abort only the discontinuous recording's original socket. A new
        // authenticated socket may already be available for history/review.
        webSocket = null;
        wsConnecting.set(false);
        connectionTracker.onClosed(generation);
        closeOwned = true;
      }
    }
    appendDiagnostic("Live microphone continuity lost: " + reason);
    if (closeOwned) {
      // The upgraded receiver preserves actually received unfinished speech
      // on disconnect as review-only; this is NOT proof of lossless capture.
      try { capture.socket.cancel(); } catch (RuntimeException ignored) {}
      if (connectionWanted.get()) scheduleReconnect(capture.generation,false);
    }
    runOnUiThread(() -> {
      if (isDestroyed() || liveCaptureFence != capture || !liveCaptureInterrupted) return;
      startButton.setText(R.string.start_recording);
      setForegroundMode(ForegroundMode.REVIEW,"");
      updateServiceHealth();
      updateTranscriptPanel();
    });
  }

  private void ensureUplinkThread() {
    if (uplinkThread != null && uplinkThread.isAlive()) return;
    final VoiceLiveCaptureFence<WebSocket> capture = liveCaptureFence;
    final boolean manual = manualCaptureFinalizationInFlight.get();
    if (!running.get() || (!manual && capture == null)) return;
    uplinkThread = new Thread(() -> uplinkLoop(capture,manual), "voice-uplink");
    uplinkThread.start();
  }

  private void uplinkLoop(VoiceLiveCaptureFence<WebSocket> liveCapture, boolean manual) {
    AudioRecord recorder = null;
    AudioRouteController route = null;
    try {
      if (!hasRequiredAudioPermissions()) {
        running.set(false);
        setForegroundMode(ForegroundMode.PERMISSION, null);
        runOnUiThread(() -> {
          if (!isDestroyed() && !running.get()) startButton.setText(R.string.start_recording);
        });
        return;
      }
      AudioInputOption selectedInput = selectPreferredInput();
      currentMicrophoneLabel = selectedInput.getLabel();
      route = new AudioRouteController(this);
      AudioDeviceInfo requestedDevice = route.prepare(this, selectedInput);
      RecordSetup setup = createAudioRecord(selectedInput);
      recorder = setup.recorder;
      int captureRate = setup.sampleRate;
      boolean builtIn = selectedInput.getCategory() == AudioInputOption.Category.BUILT_IN;
      if (!builtIn && !route.applyPreferredDevice(recorder, requestedDevice, selectedInput)) {
        throw new IllegalStateException("Android rejected the selected external microphone input");
      }
      initAudioEffects(recorder.getAudioSessionId());
      recorder.startRecording();
      if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
        throw new IllegalStateException("Android did not enter recording state");
      }
      AudioDeviceInfo routedDevice = route.waitForRoutedInput(recorder, requestedDevice, selectedInput);
      if (!manual && !liveCapture.bindInputRoute(
          routedDevice == null ? -1 : routedDevice.getId(),
          routedDevice == null ? 0 : routedDevice.getType(),
          routedDevice != null && routedDevice.isSource())) {
        throw new IllegalStateException("Live microphone route is unverified");
      }
      currentMicrophoneLabel = AudioInputCatalog.describe(routedDevice);
      appendDiagnostic("Microphone active: " + currentMicrophoneLabel + " at " + captureRate + " Hz");
      int samplesPerChunk = Math.max(1, captureRate * appConfig.frameMs / 1000);
      short[] capture = new short[samplesPerChunk];
      boolean firstMediaAccepted = false;
      while (running.get()) {
        int got = readFully(recorder, capture, samplesPerChunk, manual ? null : liveCapture);
        if (!running.get()) break;
        if (got <= 0) continue;
        byte[] pcm = resampleToConfiguredPcm(capture, got, captureRate);
        currentInputDbfs = pcmDbfs(pcm, pcm.length);
        long now = System.currentTimeMillis();
        if (now - lastLevelUiMs >= appConfig.levelUpdateMs) {
          lastLevelUiMs = now;
          updateServiceHealth();
        }
        if (!manual) {
          // Recheck at queue admission after reading and resampling. A known
          // input-route change must not join two microphone sources in one
          // live utterance, even when the network socket is still healthy.
          requireLiveInputRoute(recorder, liveCapture);
          if (!sendAudioFrame(liveCapture,pcm,pcm.length)) {
            droppedLiveFrames += 1L;
            interruptLiveCapture(liveCapture,"frame_not_queued");
            break;
          }
        } else {
          // This capture started in explicit manual mode. A settings toggle
          // while Stop awaits its save callback must not upload these bytes.
          boolean accepted;
          synchronized (manualRecordingLock) {
            accepted = manualRecordingBuffer.size() + pcm.length <= appConfig.manualRecordingMaxBytes;
            if (accepted) manualRecordingBuffer.write(pcm, 0, pcm.length);
          }
          if (!accepted) {
            running.set(false);
            mainHandler.post(() -> setForegroundMode(ForegroundMode.REVIEW, getString(R.string.recording_limit)));
            break;
          }
        }
        // The old loss warning must survive a failed attempt to restart.
        // Clear it only after this explicitly started recording accepted PCM.
        if (!firstMediaAccepted) {
          firstMediaAccepted = true;
          liveCaptureInterrupted = false;
          updateServiceHealth();
        }
        nextSeq += 1;
      }
      if (!manual && !liveCapture.interrupted()) {
        // A deliberate Stop does not certify continuity after a route loss.
        // The recorder is still owned and active until the finally block.
        if (liveCapture.hasFrames()) requireLiveInputRoute(recorder, liveCapture);
        if (!finishLiveCapture(liveCapture))
          interruptLiveCapture(liveCapture,"final_boundary_not_queued");
      }
    } catch (Exception failure) {
      // Setup failure before any accepted media has no interrupted audio
      // to recover. Do not disconnect unrelated playback just for that.
      if (!manual && liveCapture != null && !liveCapture.interrupted() && liveCapture.hasFrames())
        interruptLiveCapture(liveCapture,"microphone_or_transport_failure");
      running.set(false);
      setForegroundMode(ForegroundMode.MICROPHONE_ERROR, null);
      appendDiagnostic("Microphone failed: " + failure.getClass().getSimpleName() + " " + failure.getMessage());
      runOnUiThread(() -> {
        if (!isDestroyed() && !running.get()) startButton.setText(R.string.start_conversation);
      });
    } finally {
      releaseAudioEffects();
      try { if (recorder != null) recorder.stop(); } catch (Exception ignored) {}
      try { if (recorder != null) recorder.release(); } catch (Exception ignored) {}
      try { if (route != null) route.release(); } catch (Exception ignored) {}
      if (manual && manualCaptureFinalizationInFlight.get())
        mainHandler.post(this::finishManualRecordingCapture);
      updateServiceHealth();
    }
  }

  private static final class RecordSetup {
    final AudioRecord recorder;
    final int sampleRate;
    RecordSetup(AudioRecord recorder, int sampleRate) {
      this.recorder = recorder;
      this.sampleRate = sampleRate;
    }
  }

  private RecordSetup createAudioRecord(AudioInputOption input) {
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
        != PackageManager.PERMISSION_GRANTED) {
      throw new SecurityException("Microphone permission revoked");
    }
    int source = input != null && input.isBluetooth()
        ? MediaRecorder.AudioSource.VOICE_COMMUNICATION
        : MediaRecorder.AudioSource.MIC;
    int[] rates = input != null && input.isBluetooth()
        ? new int[]{appConfig.sampleRate, 8000, 32000, 48000}
        : new int[]{appConfig.sampleRate, 48000, 44100, 32000};
    StringBuilder failures = new StringBuilder();
    for (int rate : rates) {
      int minimum = AudioRecord.getMinBufferSize(rate, CHANNEL_CONFIG_IN, AUDIO_FORMAT);
      if (minimum <= 0) continue;
      int bufferSize = Math.max(minimum * 2, rate * 2 * 4);
      AudioRecord candidate = null;
      try {
        candidate = new AudioRecord(source, rate, CHANNEL_CONFIG_IN, AUDIO_FORMAT, bufferSize);
        if (candidate.getState() == AudioRecord.STATE_INITIALIZED) {
          return new RecordSetup(candidate, rate);
        }
        failures.append(rate).append(" Hz state ").append(candidate.getState()).append("; ");
      } catch (RuntimeException failure) {
        failures.append(rate).append(" Hz ").append(failure.getClass().getSimpleName()).append("; ");
      }
      try { if (candidate != null) candidate.release(); } catch (Exception ignored) {}
    }
    throw new IllegalStateException("No supported microphone rate. " + failures);
  }

  private AudioInputOption selectPreferredInput() {
    List<AudioInputOption> current = AudioInputCatalog.list(this);
    synchronized (microphoneInputs) {
      microphoneInputs.clear();
      microphoneInputs.addAll(current);
    }
    if (current.isEmpty()) return AudioInputOption.systemDefault();
    for (AudioInputOption input : current) {
      if (input.getDeviceId() == selectedDeviceId) return input;
    }
    String savedLabel = historyPrefs.getString(MIC_LABEL_PREF_KEY, "");
    if (savedLabel != null && !savedLabel.isEmpty()) {
      for (AudioInputOption input : current) {
        if (savedLabel.equals(input.getLabel())) {
          selectedDeviceId = input.getDeviceId();
          return input;
        }
      }
    }
    for (AudioInputOption input : current) {
      if (input.isBluetooth()) {
        selectedDeviceId = input.getDeviceId();
        saveMicrophoneSelection(input, false);
        return input;
      }
    }
    for (AudioInputOption input : current) {
      if (input.getCategory() == AudioInputOption.Category.BUILT_IN) {
        selectedDeviceId = input.getDeviceId();
        saveMicrophoneSelection(input, false);
        return input;
      }
    }
    AudioInputOption fallback = current.get(0);
    selectedDeviceId = fallback.getDeviceId();
    saveMicrophoneSelection(fallback, false);
    return fallback;
  }

  private void saveMicrophoneSelection(AudioInputOption input, boolean userSelected) {
    if (input == null) return;
    currentMicrophoneLabel = input.getLabel();
    historyPrefs.edit()
        .putInt(MIC_DEVICE_PREF_KEY, input.getDeviceId())
        .putString(MIC_LABEL_PREF_KEY, input.getLabel())
        .putBoolean(MIC_USER_SELECTED_PREF_KEY,
            userSelected || historyPrefs.getBoolean(MIC_USER_SELECTED_PREF_KEY, false))
        .apply();
  }

  private void refreshPreferredMicrophonePreview() {
    if (!hasRequiredAudioPermissions()) {
      currentMicrophoneLabel = getString(R.string.microphone_permission_denied);
      return;
    }
    try {
      currentMicrophoneLabel = selectPreferredInput().getLabel();
    } catch (Exception failure) {
      currentMicrophoneLabel = getString(R.string.microphone_unknown);
      appendDiagnostic("Microphone list failed: " + failure.getClass().getSimpleName());
    }
  }

  private void showSettingsDialog() {
    refreshPreferredMicrophonePreview();
    LinearLayout content = new LinearLayout(this);
    content.setOrientation(LinearLayout.VERTICAL);
    content.setPadding(dp(20), dp(8), dp(20), 0);

    TextView version = new TextView(this);
    version.setId(R.id.voice_version);
    version.setText(getString(R.string.version_label, buildLabel()));
    version.setTextSize(14);
    version.setPadding(0, 0, 0, dp(12));
    content.addView(version, fullWrap());

    // A private WSS bearer must never be embedded in a distributed APK.
    // The settings screen exposes only whether a device-local protected key
    // exists, not the value, fingerprint, preview or encrypted blob.
    TextView privateVoiceTitle = new TextView(this);
    privateVoiceTitle.setText(R.string.voice_private_connection_title);
    privateVoiceTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
    privateVoiceTitle.setTextSize(16);
    content.addView(privateVoiceTitle, fullWrap());
    boolean privateKeyReady = VoiceCredentialVault.configured(this);
    TextView privateVoiceStatus = new TextView(this);
    privateVoiceStatus.setText(privateKeyReady
        ? R.string.voice_private_connection_ready : R.string.voice_private_connection_missing);
    privateVoiceStatus.setTextSize(13);
    content.addView(privateVoiceStatus, fullWrap());
    MaterialButton privateKeySetup = new MaterialButton(this);
    privateKeySetup.setId(R.id.voice_private_key_setup);
    privateKeySetup.setText(privateKeyReady
        ? R.string.voice_private_connection_replace : R.string.voice_private_connection_add);
    privateKeySetup.setMinHeight(dp(48));
    privateKeySetup.setEnabled(!running.get());
    content.addView(privateKeySetup, fullWrap());
    MaterialButton privateKeyRemove = new MaterialButton(this);
    privateKeyRemove.setId(R.id.voice_private_key_remove);
    privateKeyRemove.setText(R.string.voice_private_connection_remove);
    privateKeyRemove.setMinHeight(dp(48));
    privateKeyRemove.setEnabled(privateKeyReady && !running.get());
    content.addView(privateKeyRemove, fullWrap());

    TextView microphone = new TextView(this);
    microphone.setText(getString(R.string.microphone_current,
        currentMicrophoneLabel.isEmpty() ? getString(R.string.microphone_unknown) : currentMicrophoneLabel));
    microphone.setTextSize(16);
    content.addView(microphone, fullWrap());
    MaterialButton change = new MaterialButton(this);
    change.setText(R.string.change_microphone);
    change.setMinHeight(dp(48));
    change.setEnabled(!running.get());
    content.addView(change, fullWrap());

    TextView automationTitle = new TextView(this);
    automationTitle.setText(R.string.automation_title);
    automationTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
    automationTitle.setTextSize(16);
    automationTitle.setPadding(0, dp(12), 0, 0);
    content.addView(automationTitle, fullWrap());

    MaterialCheckBox transcription = new MaterialCheckBox(this);
    transcription.setId(R.id.voice_auto_transcribe);
    transcription.setText(R.string.automatic_transcription);
    transcription.setChecked(autoTranscribe);
    transcription.setEnabled(!running.get());
    transcription.setMinHeight(dp(48));
    content.addView(transcription, fullWrap());
    TextView transcriptionDetail = new TextView(this);
    transcriptionDetail.setText(R.string.automatic_transcription_detail);
    transcriptionDetail.setTextSize(13);
    content.addView(transcriptionDetail, fullWrap());

    MaterialCheckBox automatic = new MaterialCheckBox(this);
    automatic.setId(R.id.voice_auto_send);
    automatic.setText(R.string.send_automatically);
    automatic.setChecked(autoSend);
    automatic.setEnabled(autoTranscribe && !running.get());
    automatic.setMinHeight(dp(48));
    content.addView(automatic, fullWrap());

    TextInputLayout vocabLayout = new TextInputLayout(this);
    vocabLayout.setId(R.id.voice_vocabulary);
    vocabLayout.setHint(R.string.vocabulary_title);
    TextInputEditText vocabEdit = new TextInputEditText(vocabLayout.getContext());
    vocabEdit.setHint(R.string.vocabulary_hint);
    vocabEdit.setMinLines(useWideShortLayout() ? 2 : 4);
    vocabEdit.setMaxLines(useWideShortLayout() ? 4 : 8);
    vocabEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    StringBuilder vocabText = new StringBuilder();
    for (String term : currentVocabulary) {
      if (vocabText.length() > 0) vocabText.append('\n');
      vocabText.append(term);
    }
    vocabEdit.setText(vocabText.toString());
    vocabLayout.addView(vocabEdit, fullWrap());
    content.addView(vocabLayout, fullWrap());
    MaterialButton saveVocab = new MaterialButton(this);
    saveVocab.setId(R.id.voice_save_vocabulary);
    saveVocab.setText(R.string.save_vocabulary);
    saveVocab.setMinHeight(dp(48));
    content.addView(saveVocab, fullWrap());

    if (replayUserAvailable || replayAssistantAvailable) {
      TextView audioTitle = new TextView(this);
      audioTitle.setText(R.string.recent_audio);
      audioTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
      audioTitle.setTextSize(16);
      audioTitle.setPadding(0, dp(12), 0, 0);
      content.addView(audioTitle, fullWrap());
      LinearLayout recentAudio = new LinearLayout(this);
      recentAudio.setOrientation(LinearLayout.HORIZONTAL);
      MaterialButton loadUser = new MaterialButton(this);
      loadUser.setText(R.string.load_mine);
      loadUser.setMinHeight(dp(48));
      loadUser.setEnabled(replayUserAvailable);
      MaterialButton loadAssistant = new MaterialButton(this);
      loadAssistant.setText(R.string.load_answer);
      loadAssistant.setMinHeight(dp(48));
      loadAssistant.setEnabled(replayAssistantAvailable);
      recentAudio.addView(loadUser, weightedWrap());
      recentAudio.addView(loadAssistant, weightedWrap());
      content.addView(recentAudio, fullWrap());
      loadUser.setOnClickListener(v -> requestReplay("user"));
      loadAssistant.setOnClickListener(v -> requestReplay("assistant"));
    }

    diagnosticsButton = new MaterialButton(this);
    diagnosticsButton.setId(R.id.voice_diagnostics);
    diagnosticsButton.setText(R.string.diagnostics);
    diagnosticsButton.setMinHeight(dp(48));
    content.addView(diagnosticsButton, fullWrap());

    ScrollView settingsScroll = new ScrollView(this);
    settingsScroll.setFillViewport(true);
    settingsScroll.addView(content, fullWrap());
    AlertDialog dialog = new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.settings_title)
        .setView(settingsScroll)
        .setPositiveButton(R.string.done, null)
        .create();

    privateKeySetup.setOnClickListener(v -> {
      dialog.dismiss();
      showPrivateVoiceKeyEntry();
    });
    privateKeyRemove.setOnClickListener(v -> {
      dialog.dismiss();
      new MaterialAlertDialogBuilder(this)
          .setTitle(R.string.voice_private_connection_remove)
          .setMessage(R.string.voice_private_connection_remove_confirm)
          .setNegativeButton(R.string.back, null)
          .setPositiveButton(R.string.voice_private_connection_remove, (prompt, ignored) -> {
            if (!VoiceCredentialVault.clear(this)) {
              setForegroundMode(ForegroundMode.UNAVAILABLE,
                  getString(R.string.voice_private_connection_remove_failed));
              return;
            }
            connectionWanted.set(false);
            typedSendPending = false;
            captureStartPending = false;
            closeCurrentSocket("private_credential_removed", true);
            setForegroundMode(ForegroundMode.UNAVAILABLE,
                getString(R.string.voice_private_connection_remove_done));
            updateTranscriptPanel();
          })
          .show();
    });
    change.setOnClickListener(v -> {
      dialog.dismiss();
      showMicrophonePicker();
    });
    transcription.setOnCheckedChangeListener((button, checked) -> {
      if (running.get()) return;
      if (manualRecoveryAuthorized != null) {
        manualTranscribePending = false;
        sendControl("draft_claim", "recording_mode_changed", -1, 0.0, 0.0);
      }
      clearManualRecoveryConsent();
      autoTranscribe = checked;
      if (!checked) autoSend = false;
      automatic.setChecked(autoSend);
      automatic.setEnabled(checked && !running.get());
      historyPrefs.edit()
          .putBoolean(AUTO_TRANSCRIBE_PREF_KEY, autoTranscribe)
          .putBoolean(AUTO_SEND_PREF_KEY, autoSend)
          .apply();
      sendClientState();
      updateTranscriptPanel();
    });
    automatic.setOnCheckedChangeListener((button, checked) -> {
      if (running.get()) return;
      autoSend = VoiceAutomationPolicy.effectiveAutoSend(autoTranscribe, checked);
      if (automatic.isChecked() != autoSend) automatic.setChecked(autoSend);
      historyPrefs.edit().putBoolean(AUTO_SEND_PREF_KEY, autoSend).apply();
      sendClientState();
      updateTranscriptPanel();
      // A preference change cannot authorize an already retained draft.
    });
    saveVocab.setOnClickListener(v -> {
      setVocabularyFromText(vocabEdit.getText() == null ? "" : vocabEdit.getText().toString(), true);
      sendVocabulary();
      saveVocab.setText(R.string.vocabulary_saved);
    });
    diagnosticsButton.setOnClickListener(v -> {
      dialog.dismiss();
      showDiagnosticsDialog();
    });
    dialog.show();
  }

  private void showPrivateVoiceKeyEntry() {
    // Entering a private key is a one-time explicit user action. The app
    // never exposes its value in diagnostics or in history, and a missing
    // key cannot trigger a request or a reconnect loop.
    TextInputLayout layout = new TextInputLayout(this);
    layout.setPadding(dp(20), dp(8), dp(20), 0);
    layout.setHint(R.string.voice_private_connection_hint);
    TextInputEditText field = new TextInputEditText(layout.getContext());
    field.setId(R.id.voice_private_key_entry);
    field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    field.setSingleLine(true);
    if (Build.VERSION.SDK_INT >= 26) {
      field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    }
    field.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
    layout.addView(field, fullWrap());
    AlertDialog dialog = new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.voice_private_connection_title)
        .setMessage(R.string.voice_private_connection_explain)
        .setView(layout)
        .setNegativeButton(R.string.back, null)
        .setPositiveButton(R.string.voice_private_connection_add, null)
        .create();
    dialog.setOnShowListener(ignored -> {
      if (dialog.getWindow() != null) {
        dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
      }
      dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
        String token = field.getText() == null ? "" : field.getText().toString();
        if (!VoiceCredentialVault.save(this, token)) {
          layout.setError(getString(R.string.voice_private_connection_invalid));
          return;
        }
        // Discard the visible entry immediately. The Keystore-protected
        // copy is provisioned before the first authenticated request.
        field.setText("");
        dialog.dismiss();
        connectionWanted.set(false);
        closeCurrentSocket("private_credential_updated", true);
        connectionWanted.set(true);
        typedSendPending = VoiceTypedRequestPolicy.mayRetry(
            pendingTypedRequestId, pendingTypedText, draftEdit.getText().toString());
        if (hasUsableNetwork()) connectWebSocket();
        else updateServiceHealth();
        updateTranscriptPanel();
      });
    });
    dialog.setOnDismissListener(ignored -> field.setText(""));
    dialog.show();
  }

  private void showMicrophonePicker() {
    if (running.get()) {
      new MaterialAlertDialogBuilder(this)
          .setTitle(R.string.microphone_picker_title)
          .setMessage(R.string.microphone_locked)
          .setPositiveButton(R.string.back, null)
          .show();
      return;
    }
    if (!hasRequiredAudioPermissions()) {
      requestMissingAudioPermissions();
      return;
    }
    final List<AudioInputOption> current;
    try {
      current = AudioInputCatalog.list(this);
    } catch (Exception failure) {
      appendDiagnostic("Microphone picker failed: " + failure.getClass().getSimpleName());
      return;
    }
    if (current.isEmpty()) {
      new MaterialAlertDialogBuilder(this)
          .setTitle(R.string.microphone_picker_title)
          .setMessage(R.string.microphone_none)
          .setPositiveButton(R.string.back, null)
          .show();
      return;
    }
    boolean offerBluetoothPermission = VoiceAudioPermissionPolicy.shouldOfferBluetoothAccess(
        Build.VERSION.SDK_INT, hasRequiredAudioPermissions(),
        Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(
            this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED);
    String[] labels = new String[current.size() + (offerBluetoothPermission ? 2 : 1)];
    int checked = -1;
    for (int i = 0; i < current.size(); i++) {
      AudioInputOption option = current.get(i);
      labels[i] = option.getLabel() + (option.isBluetooth() ? getString(R.string.bluetooth_suffix) : "");
      if (option.getDeviceId() == selectedDeviceId) checked = i;
    }
    labels[current.size()] = getString(R.string.refresh_microphones);
    if (offerBluetoothPermission) {
      labels[current.size() + 1] = getString(R.string.enable_bluetooth_microphones);
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.microphone_picker_title)
        .setSingleChoiceItems(labels, checked, (dialog, which) -> {
          if (which == current.size()) {
            dialog.dismiss();
            showMicrophonePicker();
            return;
          }
          if (offerBluetoothPermission && which == current.size() + 1) {
            // Ask only after the user explicitly wants Bluetooth microphones.
            dialog.dismiss();
            ActivityCompat.requestPermissions(this,
                new String[]{Manifest.permission.BLUETOOTH_CONNECT}, PERMISSION_REQUEST);
            return;
          }
          AudioInputOption selected = current.get(which);
          selectedDeviceId = selected.getDeviceId();
          saveMicrophoneSelection(selected, true);
          dialog.dismiss();
        })
        .setNegativeButton(R.string.back, null)
        .show();
  }

  private void showDiagnosticsDialog() {
    LinearLayout content = new LinearLayout(this);
    content.setOrientation(LinearLayout.VERTICAL);
    content.setPadding(dp(18), dp(8), dp(18), 0);
    TextView state = new TextView(this);
    state.setTextSize(14);
    state.setText(diagnosticsStateText());
    content.addView(state, fullWrap());
    TextView logs = new TextView(this);
    logs.setTextSize(11);
    logs.setTextIsSelectable(true);
    synchronized (diagnosticLock) {
      logs.setText(diagnosticText);
    }
    ScrollView scroll = new ScrollView(this);
    scroll.addView(logs, fullWrap());
    content.addView(scroll, new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));
    AlertDialog dialog = new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.diagnostics_title)
        .setView(content)
        .setNeutralButton(R.string.check_connection, null)
        .setPositiveButton(R.string.done, null)
        .create();
    dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
        .setOnClickListener(v -> healthCheck(state, logs)));
    dialog.show();
  }

  private void healthCheck(TextView stateView, TextView logsView) {
    Request request = new Request.Builder().url(getVoiceHealthEndpoint()).get().build();
    wsClient.newCall(request).enqueue(new Callback() {
      @Override public void onFailure(Call call, IOException failure) {
        appendDiagnostic("Health failed: " + failure.getClass().getSimpleName());
        runOnUiThread(() -> {
          stateView.setText(getString(R.string.diagnostics_with_result, diagnosticsStateText(), getString(R.string.health_failed)));
          synchronized (diagnosticLock) { logsView.setText(diagnosticText); }
        });
      }

      @Override public void onResponse(Call call, Response response) throws IOException {
        String body = response.body() == null ? "" : response.body().string();
        String result;
        if (!response.isSuccessful()) {
          result = getString(R.string.health_http, response.code());
        } else {
          try {
            JSONObject json = new JSONObject(body);
            VoiceServiceHealth h = parseComponentHealth(json.optJSONObject("components"));
            if (!Boolean.TRUE.equals(json.opt("ok")) || !Boolean.TRUE.equals(json.opt("live"))) {
              result = getString(R.string.health_failed);
            } else if (Boolean.TRUE.equals(json.opt("ready"))
                && h.notice() == VoiceServiceHealth.Notice.DEPENDENCIES_READY) {
              result = getString(R.string.health_ok);
            } else if (Boolean.FALSE.equals(json.opt("ready"))
                && h.notice() == VoiceServiceHealth.Notice.MANUAL_REVIEW_CLASSIFIER_UNAVAILABLE
                && Boolean.TRUE.equals(json.opt("manual_review_dependencies_ready"))) {
              result = getString(R.string.health_manual_only);
            } else if (Boolean.FALSE.equals(json.opt("ready"))) {
              result = getString(R.string.health_live_not_ready);
            } else {
              result = getString(R.string.health_invalid);
            }
          } catch (Exception ignored) {
            result = getString(R.string.health_invalid);
          }
        }
        appendDiagnostic(result);
        String finalResult = result;
        runOnUiThread(() -> {
          stateView.setText(getString(R.string.diagnostics_with_result, diagnosticsStateText(), finalResult));
          synchronized (diagnosticLock) { logsView.setText(diagnosticText); }
        });
      }
    });
  }

  private void handleWorkerEvent(JSONObject obj) {
    String workerId = obj.optString("worker_id", "").trim();
    String status = obj.optString("status", "none").trim();
    String eventType = obj.optString("event_type", "").trim();
    String message = obj.optString("message", "").trim();
    int sequence = obj.optInt("sequence", 0);
    if (sequence > 0) {
      if (sequence <= currentWorkerSequence) return;
      currentWorkerSequence = sequence;
    }
    boolean visible = VoiceOverviewPolicy.showWorker(status);
    String label = workerLabel(status, message);
    runOnUiThread(() -> {
      workerView.setText(label);
      workerView.setVisibility(visible ? View.VISIBLE : View.GONE);
    });
  }

  private String workerLabel(String status, String message) {
    String base;
    switch (status) {
      case "working": base = getString(R.string.background_working); break;
      case "input_required": base = getString(R.string.background_input); break;
      case "completed": base = getString(R.string.background_completed); break;
      case "failed": base = getString(R.string.background_failed); break;
      case "canceled": base = getString(R.string.background_canceled); break;
      default: base = getString(R.string.background_generic, status); break;
    }
    String clean = message == null ? "" : message.trim();
    if (clean.length() > appConfig.workerPreviewMaxChars) {
      clean = clean.substring(0, appConfig.workerPreviewMaxChars - 1).trim() + "…";
    }
    return clean.isEmpty() ? base : base + "\n" + clean;
  }

  private void forgetPendingTypedRequest() {
    pendingTypedRequestId = "";
    pendingTypedText = "";
    // Removing a confirmed ID asynchronously is safe: if this app crashes
    // before it is persisted, retrying the same ID only gets a duplicate ACK.
    historyPrefs.edit().remove(TYPED_REQUEST_PREF_KEY)
        .remove(TYPED_TEXT_PREF_KEY).apply();
  }

  private void schedulePendingTypedRetry() {
    // OkHttp callback runs off the UI thread; compare the draft only after
    // the next authenticated server hello on the main event path.
    if (VoiceTypedRequestPolicy.isValidId(pendingTypedRequestId)) {
      typedSendPending = true;
    }
  }

  private boolean persistTypedIdentity(String value) {
    if (VoiceTypedRequestPolicy.mayRetry(pendingTypedRequestId, pendingTypedText, value))
      return true;
    String nextRequestId = java.util.UUID.randomUUID().toString().replace("-", "");
    // Persist the exact explicit Send before either connecting or transmitting.
    // A reconnect must never allocate a replacement identity for edited text.
    boolean durable = historyPrefs.edit()
        .putString(TYPED_REQUEST_PREF_KEY, nextRequestId)
        .putString(TYPED_TEXT_PREF_KEY, value)
        .commit();
    if (!durable) {
      typedSendPending = false;
      setForegroundMode(ForegroundMode.REVIEW,
          getString(R.string.voice_request_id_save_failed));
      appendDiagnostic("Typed request could not be saved; no message sent.");
      updateTranscriptPanel();
      return false;
    }
    pendingTypedRequestId = nextRequestId;
    pendingTypedText = value;
    return true;
  }

  private void retryPersistedTypedDraft() {
    String id = pendingTypedRequestId;
    String authorizedText = pendingTypedText;
    String currentDraft = draftEdit.getText().toString();
    if (!VoiceTypedRequestPolicy.mayRetryAfterReconnect(
        pendingTurnId, id, authorizedText, currentDraft)) {
      typedSendPending = false;
      setForegroundMode(ForegroundMode.REVIEW,
          getString(R.string.voice_retry_changed_draft));
      updateTranscriptPanel();
      return;
    }
    WebSocket socket = webSocket;
    if (socket == null || !connectionTracker.isOpen() || !connectionTracker.hasHello()
        || !VoiceCredentialVault.configured(this)) {
      // Keep the exact durable operation; no new identity is allocated here.
      return;
    }
    // A retry cannot route through the generic explicit Send handler,
    // which may choose a speech turn.
    sendAuthorizedDraft(socket, authorizedText, "", id);
  }

  private void sendAuthorizedDraft(WebSocket socket, String value,
      String speechTurn, String typedId) {
    boolean typed = speechTurn.isEmpty();
    try {
      JSONObject obj = new JSONObject();
      if (typed) {
        if (!VoiceTypedRequestPolicy.isValidId(typedId))
          throw new IllegalStateException("Missing durable typed request identity");
        obj.put("type", "text_turn");
        obj.put("client_request_id", typedId);
      } else {
        obj.put("type", "submit");
        obj.put("turn_id", speechTurn);
      }
      obj.put("text", value);
      if (!socket.send(obj.toString())) throw new IOException("WebSocket send rejected");
      typedSendPending = false;
      sendDraftButton.setEnabled(false);
      setPrimaryStatus(getString(R.string.sending_transcript), getString(R.string.detail_thinking));
    } catch (Exception failure) {
      typedSendPending = typed && VoiceTypedRequestPolicy.isValidId(typedId);
      appendDiagnostic("Submit failed: " + failure.getClass().getSimpleName());
      setForegroundMode(typed ? ForegroundMode.RECONNECTING : ForegroundMode.REVIEW,
          getString(typed ? R.string.not_connected_action : R.string.voice_speech_send_uncertain));
      updateTranscriptPanel();
    }
  }

  private void submitDraft() {
    if (manualRecoveryOffer != null || manualRecoveryAuthorized != null) {
      setForegroundMode(ForegroundMode.REVIEW, getString(R.string.voice_manual_recovery_send_withheld));
      return;
    }
    String value = draftEdit.getText().toString().trim();
    if (value.isEmpty()) {
      setForegroundMode(ForegroundMode.REVIEW, getString(R.string.transcript_empty));
      return;
    }
    // Only the explicit Send button enters this path. A missing credential
    // cannot arm an automatic request or create a misleading pending state.
    if (!VoiceCredentialVault.configured(this)) {
      typedSendPending = false;
      connectionWanted.set(false);
      captureStartPending = false;
      setForegroundMode(ForegroundMode.UNAVAILABLE, getString(R.string.voice_auth_missing));
      appendDiagnostic("Message kept locally; no service credential, no send attempted.");
      updateTranscriptPanel();
      return;
    }
    String speechTurn = pendingTurnId;
    boolean typed = speechTurn.isEmpty();
    if (typed && !persistTypedIdentity(value)) return;
    String typedId = typed ? pendingTypedRequestId : "";
    WebSocket socket = webSocket;
    if (socket == null || !connectionTracker.isOpen() || !connectionTracker.hasHello()) {
      // An explicitly sent typed request has a durable exact identity. A
      // speech draft instead remains for manual review on reconnect; never
      // reinterpret its content as a new typed operation.
      typedSendPending = typed;
      connectionWanted.set(true);
      setForegroundMode(typed ? ForegroundMode.CONNECTING : ForegroundMode.REVIEW,
          getString(typed ? R.string.detail_connecting : R.string.voice_speech_send_reconnect));
      if (hasUsableNetwork()) connectWebSocket();
      else updateServiceHealth();
      updateTranscriptPanel();
      return;
    }
    sendAuthorizedDraft(socket, value, speechTurn, typedId);
  }

  private void loadLocalVocabulary() {
    currentVocabulary.clear();
    String raw = historyPrefs.getString(VOCAB_PREF_KEY, "");
    if (raw == null || raw.trim().isEmpty()) return;
    java.util.HashSet<String> seen = new java.util.HashSet<>();
    for (String line : raw.split("\n")) {
      String term = line.trim();
      if (term.isEmpty()) continue;
      String key = term.toLowerCase(Locale.ROOT);
      if (seen.add(key)) currentVocabulary.add(term);
    }
  }

  private void saveLocalVocabulary(boolean configured) {
    StringBuilder raw = new StringBuilder();
    for (String term : currentVocabulary) {
      if (raw.length() > 0) raw.append('\n');
      raw.append(term);
    }
    if (configured) userVocabularyConfigured = true;
    historyPrefs.edit()
        .putString(VOCAB_PREF_KEY, raw.toString())
        .putBoolean(VOCAB_CONFIGURED_PREF_KEY, userVocabularyConfigured)
        .apply();
  }

  private void setVocabularyFromText(String text, boolean configured) {
    currentVocabulary.clear();
    java.util.HashSet<String> seen = new java.util.HashSet<>();
    for (String line : (text == null ? "" : text).split("\n")) {
      String term = line.trim();
      if (term.isEmpty() || term.length() > 96) continue;
      String key = term.toLowerCase(Locale.ROOT);
      if (seen.add(key)) currentVocabulary.add(term);
      if (currentVocabulary.size() >= 500) break;
    }
    saveLocalVocabulary(configured);
  }

  private void sendVocabulary() {
    WebSocket socket = webSocket;
    if (socket == null || !connectionTracker.isOpen() || !connectionTracker.hasHello()) return;
    try {
      JSONObject obj = new JSONObject();
      obj.put("type", "vocabulary_update");
      JSONArray terms = new JSONArray();
      for (String term : currentVocabulary) terms.put(term);
      obj.put("terms", terms);
      if (!socket.send(obj.toString())) throw new IOException("WebSocket send rejected");
    } catch (Exception failure) {
      appendDiagnostic("Vocabulary sync failed: " + failure.getClass().getSimpleName());
    }
  }

  private File manualRecordingFile() {
    return new File(getFilesDir(), MANUAL_RECORDING_FILE);
  }

  private boolean beginNewManualCaptureEpoch() {
    synchronized (manualUploadIdentityLock) {
      return historyPrefs.edit()
          .remove(MANUAL_UPLOAD_ID_PREF_KEY)
          .remove(MANUAL_UPLOAD_SHA_PREF_KEY)
          .putBoolean(MANUAL_REPLACEMENT_PENDING_PREF_KEY, true)
          .commit();
    }
  }

  private boolean confirmNewManualRecordingSaved() {
    synchronized (manualUploadIdentityLock) {
      // Called only after the fresh capture was written and fsynced.
      return historyPrefs.edit().remove(MANUAL_REPLACEMENT_PENDING_PREF_KEY).commit();
    }
  }

  private boolean clearManualUploadIdentity() {
    synchronized (manualUploadIdentityLock) {
      return historyPrefs.edit()
          .remove(MANUAL_UPLOAD_ID_PREF_KEY)
          .remove(MANUAL_UPLOAD_SHA_PREF_KEY)
          .remove(MANUAL_REPLACEMENT_PENDING_PREF_KEY)
          .commit();
    }
  }

  private VoiceManualUploadIdentity durableManualUploadIdentity(byte[] pcm)
      throws IOException {
    synchronized (manualUploadIdentityLock) {
      try {
        if (historyPrefs.getBoolean(MANUAL_REPLACEMENT_PENDING_PREF_KEY, false))
          throw new IOException("Unfinished manual capture must not be uploaded");
      } catch (ClassCastException corruptFlag) {
        throw new IOException("Manual recording replacement state is invalid", corruptFlag);
      }
      final String priorId = historyPrefs.getString(MANUAL_UPLOAD_ID_PREF_KEY, "");
      final String priorSha = historyPrefs.getString(MANUAL_UPLOAD_SHA_PREF_KEY, "");
      final VoiceManualUploadIdentity identity;
      try {
        identity = VoiceManualUploadIdentity.resolve(priorId, priorSha, pcm);
      } catch (IllegalArgumentException invalid) {
        // Changed or corrupted saved metadata is NOT a license to generate a
        // second operation ID and possibly replay an earlier unknown action.
        throw new IOException("Saved manual recording identity requires review", invalid);
      }
      if (identity.newlyCreated && !historyPrefs.edit()
          .putString(MANUAL_UPLOAD_ID_PREF_KEY, identity.id)
          .putString(MANUAL_UPLOAD_SHA_PREF_KEY, identity.pcmSha256)
          .commit()) {
        throw new IOException("Unable to persist manual upload identity");
      }
      return identity;
    }
  }

  private boolean persistManualRecording() {
    byte[] pcm;
    synchronized (manualRecordingLock) { pcm = manualRecordingBuffer.toByteArray(); }
    File target = manualRecordingFile();
    if (pcm.length == 0) {
      if (target.exists()) target.delete();
      return false;
    }
    File temp = new File(getFilesDir(), MANUAL_RECORDING_FILE + ".tmp");
    try (FileOutputStream out = new FileOutputStream(temp)) {
      out.write(pcm);
      out.getFD().sync();
      if (target.exists() && !target.delete()) throw new IOException("Could not replace saved recording");
      if (!temp.renameTo(target)) throw new IOException("Could not publish saved recording");
      return true;
    } catch (Exception failure) {
      appendDiagnostic("Recording save failed: " + failure.getClass().getSimpleName());
      temp.delete();
      return false;
    }
  }

  private void restoreManualRecording() {
    boolean replacementPending;
    try {
      replacementPending = historyPrefs.getBoolean(
          MANUAL_REPLACEMENT_PENDING_PREF_KEY, false);
    } catch (ClassCastException corruptFlag) {
      replacementPending = true; // Never interpret corrupted metadata as a fresh intent.
    }
    if (!VoiceManualCaptureEpochPolicy.mayRestoreSavedAudio(replacementPending)) {
      appendDiagnostic("Interrupted manual recording replacement; old saved audio withheld from automatic retry.");
      return;
    }
    File file = manualRecordingFile();
    if (!file.isFile() || file.length() <= 0 || file.length() > appConfig.manualRecordingMaxBytes) {
      if (file.exists() && file.length() > appConfig.manualRecordingMaxBytes) file.delete();
      return;
    }
    try (FileInputStream in = new FileInputStream(file)) {
      byte[] data = new byte[(int) file.length()];
      int offset = 0;
      while (offset < data.length) {
        int got = in.read(data, offset, data.length - offset);
        if (got < 0) break;
        offset += got;
      }
      if (offset != data.length) throw new IOException("Short recording read");
      synchronized (manualRecordingLock) {
        manualRecordingBuffer.reset();
        manualRecordingBuffer.write(data, 0, data.length);
      }
      manualRecordingAvailable = true;
      if (userPlayer != null) userPlayer.setStaticPcm(data);
      updateTranscriptPanel();
    } catch (Exception failure) {
      appendDiagnostic("Recording restore failed: " + failure.getClass().getSimpleName());
      file.delete();
    }
  }

  private void deleteManualRecordingFile() {
    File file = manualRecordingFile();
    if (file.exists() && !file.delete()) appendDiagnostic("Could not remove saved recording file.");
  }

  private void clearManualRecording() {
    clearManualRecoveryConsent();
    manualAcknowledgedTurnId = "";
    manualAcknowledgedUploadId = "";
    synchronized (manualRecordingLock) { manualRecordingBuffer.reset(); }
    manualRecordingAvailable = false;
    manualTranscribePending = false;
    deleteManualRecordingFile();
    if (!clearManualUploadIdentity()) {
      appendDiagnostic("Could not clear the old manual upload identity.");
    }
    if (userPlayer != null) userPlayer.setStaticPcm(null);
    updateTranscriptPanel();
  }

  private void finishManualRecordingCapture() {
    try {
      if (!VoiceManualCaptureEpochPolicy.captureIsManual(
          manualCaptureFinalizationInFlight.get())) return;
      byte[] pcm;
      synchronized (manualRecordingLock) { pcm = manualRecordingBuffer.toByteArray(); }
      if (userPlayer != null) userPlayer.setStaticPcm(pcm);
      boolean written = pcm.length > 0 && persistManualRecording();
      // Invalidate the crash tombstone only after fresh PCM is durable.
      boolean committed = written && confirmNewManualRecordingSaved();
      manualRecordingAvailable = VoiceManualCaptureEpochPolicy.mayTranscribe(
          written, !committed);
      runOnUiThread(() -> startButton.setText(R.string.start_recording));
      if (!manualRecordingAvailable && pcm.length > 0) {
        appendDiagnostic("Manual recording could not be committed safely; transcription withheld.");
        setForegroundMode(ForegroundMode.REVIEW,
            "Saved audio needs storage repair before transcription; no upload was sent.");
      } else {
        setForegroundMode(
            manualRecordingAvailable ? ForegroundMode.REVIEW : ForegroundMode.READY,
            manualRecordingAvailable ? getString(R.string.recording_ready) : getString(R.string.detail_ready_text));
      }
      updateTranscriptPanel();
    } finally {
      // A second capture must never run before this posted saving callback
      // finished, even though Stop already changed running to false.
      manualCaptureFinalizationInFlight.set(false);
    }
  }

  private boolean manualRecordingRelevant() {
    return manualTranscribePending || (manualRecordingAvailable && !autoTranscribe)
        || manualCaptureFinalizationInFlight.get();
  }

  private boolean manualUploadReady(long generation) {
    return connectionTracker.hasHello(generation) && VoiceManualUploadIdentity.mayUpload(generation,
        manualUploadHelloGeneration, manualUploadReadyGeneration, connectionTracker.isOpen())
        && connectionTracker.owns(generation);
  }

  private void holdManualUploadForCompatibilityReview() {
    manualTranscribePending = false;
    setForegroundMode(ForegroundMode.REVIEW, getString(R.string.voice_manual_upload_incompatible));
    updateTranscriptPanel();
  }

  private void clearManualRecoveryConsent() {
    manualRecoveryAuthorized = null;
    manualRecoveryOffer = null;
  }

  private boolean manualRecoveryReady(long generation) {
    return manualUploadReady(generation) && manualRecoveryHelloGeneration == generation
        && manualRecoveryReadyGeneration == generation;
  }

  private boolean mayConfirmManualRecovery(VoiceManualUploadIdentity.RecoveryOffer offer) {
    long generation = connectionTracker.currentGeneration();
    return offer != null && offer.mayConfirm(manualRecoveryOffer,generation,
        historyPrefs.getString(MANUAL_UPLOAD_ID_PREF_KEY, ""),
        historyPrefs.getString(MANUAL_UPLOAD_SHA_PREF_KEY, ""), manualRecoveryReady(generation),
        manualRecordingAvailable && !running.get() && !manualTranscribePending
            && !manualUploadInFlight.get() && !manualCaptureFinalizationInFlight.get()
            && !typedSendPending && !autoTranscribe, !userClaimedDraft);
  }

  private void onExplicitTranscribeClick() {
    VoiceManualUploadIdentity.RecoveryOffer offer = manualRecoveryOffer;
    if (offer == null) {
      transcribeManualRecording();
      return;
    }
    if (!mayConfirmManualRecovery(offer)) {
      setForegroundMode(ForegroundMode.REVIEW, getString(R.string.voice_manual_recovery_stale));
      return;
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.voice_manual_recovery_title)
        .setMessage(R.string.voice_manual_recovery_confirm)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(R.string.voice_manual_recovery_button, (dialog, which) -> {
          if (!mayConfirmManualRecovery(offer)) {
            setForegroundMode(ForegroundMode.REVIEW, getString(R.string.voice_manual_recovery_stale));
            return;
          }
          manualRecoveryAuthorized = offer;
          transcribeManualRecording();
        }).show();
  }

  private void transcribeManualRecording() {
    final VoiceManualUploadIdentity.RecoveryOffer recovery = manualRecoveryAuthorized;
    // Ready/hello callbacks are not recovery consent. Only the positive
    // confirmation for this exact current offer can arm a recovery upload.
    if (manualRecoveryOffer != null && recovery != manualRecoveryOffer) return;
    if (recovery != null && !mayConfirmManualRecovery(recovery)) {
      clearManualRecoveryConsent();
      manualTranscribePending = false;
      return;
    }
    if (!manualRecordingAvailable || running.get() || manualCaptureFinalizationInFlight.get()) return;
    byte[] pcm;
    synchronized (manualRecordingLock) { pcm = manualRecordingBuffer.toByteArray(); }
    if (pcm.length == 0) return;
    WebSocket socket = webSocket;
    if (socket == null || !connectionTracker.isOpen() || !connectionTracker.hasHello()) {
      manualTranscribePending = true;
      connectionWanted.set(true);
      setForegroundMode(ForegroundMode.CONNECTING, getString(R.string.transcribe_needs_connection));
      if (hasUsableNetwork()) connectWebSocket();
      return;
    }
    final long uploadGeneration = connectionTracker.currentGeneration();
    if (manualUploadHelloGeneration != uploadGeneration) {
      holdManualUploadForCompatibilityReview();
      return;
    }
    if (!manualUploadReady(uploadGeneration)) {
      manualTranscribePending = true;
      setForegroundMode(ForegroundMode.CONNECTING, getString(R.string.transcribe_needs_connection));
      updateTranscriptPanel();
      return;
    }
    if (!manualUploadInFlight.compareAndSet(false, true)) return;
    final VoiceManualUploadIdentity identity;
    try {
      // Commit the ID and the exact PCM digest durably BEFORE any upload frame.
      // Lost network ACKs must reuse this pair, not generate another intent.
      if (recovery != null && (!recovery.matches(connectionTracker.currentGeneration(),
              historyPrefs.getString(MANUAL_UPLOAD_ID_PREF_KEY, ""),
              historyPrefs.getString(MANUAL_UPLOAD_SHA_PREF_KEY, ""))
          || !recovery.sha.equals(VoiceManualUploadIdentity.sha256(pcm))))
        throw new IOException("Recovery audio or identity changed");
      identity = durableManualUploadIdentity(pcm);
      if (recovery != null && !recovery.matchesRecording(identity))
        throw new IOException("Recovery must use the retained identity");
    } catch (IOException failure) {
      manualRecoveryAuthorized = null;
      manualUploadInFlight.set(false);
      manualTranscribePending = false;
      appendDiagnostic("Manual audio identity persistence failed: " + failure.getClass().getSimpleName());
      setForegroundMode(ForegroundMode.REVIEW,
          "Saved recording retained; automatic retry withheld for review.");
      return;
    }
    manualTranscribePending = true;
    setForegroundMode(ForegroundMode.TRANSCRIBING, null);
    updateTranscriptPanel();
    Thread uploader = new Thread(() -> {
      try {
        JSONObject begin = new JSONObject();
        begin.put("type", "begin_manual_utterance");
        begin.put("reason", "manual_transcribe");
        begin.put("manual_upload_id", identity.id);
        begin.put("manual_audio_sha256", identity.pcmSha256);
        begin.put("manual_upload_protocol", VoiceManualUploadIdentity.PROTOCOL);
        begin.put("manual_upload_completion_protocol", VoiceManualUploadIdentity.COMPLETION_PROTOCOL);
        if (recovery != null) {
          if (manualRecoveryAuthorized != recovery || !manualRecoveryReady(uploadGeneration))
            throw new IOException("Recovery confirmation expired");
          begin.put("manual_recovery_protocol", VoiceManualUploadIdentity.RECOVERY_PROTOCOL);
          begin.put("manual_recover_unverified_turn_id", recovery.turn);
        }
        if (socket != webSocket || !manualUploadReady(uploadGeneration) || !manualTranscribePending)
          throw new IOException("Manual upload canceled before start");
        if (!socket.send(begin.toString())) throw new IOException("Manual upload start rejected");
        int chunk = Math.max(2, appConfig.sampleRate * 2 * appConfig.frameMs / 1000);
        for (int offset = 0; offset < pcm.length; offset += chunk) {
          if (socket != webSocket || !manualUploadReady(uploadGeneration) || !manualTranscribePending)
            throw new IOException("Manual upload canceled or connection changed");
          long deadline = System.currentTimeMillis() + Math.max(appConfig.connectTimeoutMs, 15000L);
          while (socket.queueSize() > appConfig.maxQueuedAudioBytes / 2L) {
            if (System.currentTimeMillis() >= deadline) throw new IOException("Manual audio upload backpressure timeout");
            Thread.sleep(10L);
            if (socket != webSocket || !manualUploadReady(uploadGeneration) || !manualTranscribePending)
              throw new IOException("Manual upload canceled during backpressure");
          }
          if (socket != webSocket || !manualUploadReady(uploadGeneration) || !manualTranscribePending)
            throw new IOException("Manual upload canceled before PCM");
          int length = Math.min(chunk, pcm.length - offset);
          if (!socket.send(ByteString.of(pcm, offset, length))) throw new IOException("Manual audio upload rejected");
        }
        if (socket != webSocket || !manualUploadReady(uploadGeneration) || !manualTranscribePending)
          throw new IOException("Manual upload canceled before completion");
        JSONObject end = new JSONObject();
        end.put("type", "end_utterance");
        end.put("reason", "manual_transcribe");
        if (!socket.send(end.toString())) throw new IOException("Manual upload end rejected");
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        mainHandler.post(() -> {
          manualTranscribePending = false;
          manualRecoveryAuthorized = null;
          updateTranscriptPanel();
        });
      } catch (Exception failure) {
        appendDiagnostic("Manual transcription upload failed: " + failure.getClass().getSimpleName());
        mainHandler.post(() -> {
          if (manualTranscribePending && socket == webSocket
              && connectionTracker.owns(uploadGeneration)) {
            // A broken stream can have queued PCM; abandon this connection.
            // The same durable identity may retry only after a compatible
            // receiver restores its state and explicitly becomes ready.
            invalidateCurrentConnection("manual_upload_interrupted");
          }
          updateTranscriptPanel();
        });
      } finally {
        manualUploadInFlight.set(false);
        mainHandler.post(this::updateTranscriptPanel);
        // If the connection was replaced while our old uploader still owned
        // the frames, the new hello may have deferred its retry. Resume only
        // the same durable ID and PCM; never create another model operation.
        if (manualTranscribePending && socket != webSocket) {
          mainHandler.post(() -> {
            if (manualTranscribePending && manualUploadReady(connectionTracker.currentGeneration()))
              transcribeManualRecording();
          });
        }
      }
    }, "manual-transcription-upload");
    uploader.start();
  }

  private static VoiceServiceHealth parseComponentHealth(JSONObject components) {
    return VoiceServiceHealth.from(components == null ? null : components::opt);
  }

  private void updateServiceHealth() {
    if (componentHealthView == null) return;
    // Compute from the current generation on the UI thread. A queued render
    // from a replaced socket cannot repaint its old dependency state.
    runOnUiThread(() -> {
      if (isDestroyed() || componentHealthView == null) return;
      onVoiceClientConnectionChanged();
      String value;
      if (!hasRequiredAudioPermissions()) {
        value = "";
      } else if (!connectionTracker.hasHello()) {
        value = connectionTracker.isOpen()
            ? getString(R.string.health_strip_checking)
            : connectionWanted.get() && hasUsableNetwork()
                ? getString(R.string.health_strip_connecting)
                : getString(R.string.health_strip_text_only);
      } else {
        VoiceServiceHealth health = connectionTracker.currentHealth(
            android.os.SystemClock.elapsedRealtime(), appConfig.heartbeatStaleMs);
        switch (health.notice()) {
          case SERVER_UNAVAILABLE:
            value=getString(R.string.health_strip_server_unavailable); break;
          case TRANSCRIPTION_UNAVAILABLE:
            value=getString(R.string.health_strip_stt_unavailable); break;
          case STORAGE_UNAVAILABLE:
            value=getString(R.string.health_strip_storage_unavailable); break;
          case DIALOGUE_UNAVAILABLE:
            value=getString(R.string.health_strip_agent_unavailable); break;
          case FULL_SERVICE_UNAVAILABLE:
            value=getString(R.string.health_strip_full_service_unavailable); break;
          case PLAYBACK_UNAVAILABLE:
            value=getString(R.string.health_strip_tts_unavailable); break;
          case MANUAL_REVIEW_CLASSIFIER_UNAVAILABLE:
            value=getString(R.string.health_strip_manual_review); break;
          case DEPENDENCIES_READY:
            value=running.get() ? getString(R.string.health_strip_mic,
                currentMicrophoneLabel.isEmpty() ? getString(R.string.microphone_unknown)
                    : currentMicrophoneLabel,currentInputDbfs) : ""; break;
          default:
            value=getString(R.string.health_strip_checking);
        }
      }
      // Reconnecting may restore normal service health, but it does not
      // restore audio which never reached the old socket. Keep this visible
      // until the user deliberately starts a new capture.
      if (liveCaptureInterrupted) value = getString(R.string.voice_capture_gap)
          + (value.isEmpty() ? "" : "\n" + value);
      componentHealthView.setText(value);
      componentHealthView.setVisibility(value.isEmpty() ? View.GONE : View.VISIBLE);
    });
  }

  private void showReplayNotice(int message) {
    runOnUiThread(() -> {
      if (!isDestroyed())
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show();
    });
  }

  private void requestReplay(String kind) {
    String turnId = "assistant".equals(kind) ? latestAssistantTurnId : latestUserTurnId;
    if (turnId.isEmpty()) {
      showReplayNotice("assistant".equals(kind) ? R.string.no_answer_audio : R.string.no_user_audio);
      return;
    }
    long generation = connectionTracker.currentGeneration();
    WebSocket socket = webSocket;
    try {
      JSONObject obj = new JSONObject();
      obj.put("type", "assistant".equals(kind) ? "replay_assistant" : "replay_user");
      obj.put("turn_id", turnId);
      VoiceReplayPolicy.Result result = VoiceReplayPolicy.send(connectionTracker, generation,
          () -> socket != null && socket == webSocket, () -> socket.send(obj.toString()));
      if (result != VoiceReplayPolicy.Result.QUEUED) {
        showReplayNotice(result == VoiceReplayPolicy.Result.NOT_CONNECTED
            ? R.string.not_connected_action : R.string.replay_request_failed);
        appendDiagnostic("Replay not queued: " + result.name());
      }
      // A transport enqueue is not proof of playback. The matching server
      // start event, rather than a click, changes the media presentation.
    } catch (Exception failure) {
      showReplayNotice(R.string.replay_request_failed);
      appendDiagnostic("Replay request failed: " + failure.getClass().getSimpleName());
    }
  }

  private void setDraftText(String text, boolean editable) {
    String value = text == null ? "" : text;
    runOnUiThread(() -> {
      // A queued ASR UI update may arrive AFTER the human has begun editing.
      if (userClaimedDraft) return;
      updatingDraftFromServer = true;
      try {
        draftEdit.setText(value);
        draftEdit.setSelection(draftEdit.length());
        draftEdit.setEnabled(true);
      } finally {
        updatingDraftFromServer = false;
      }
      updateTranscriptPanel();
    });
  }

  private void clearDraftIfMatches(String submittedText) {
    runOnUiThread(() -> {
      if (submittedText == null || !submittedText.equals(
          draftEdit.getText().toString().trim())) return;
      speechDraftVisible = false;
      userClaimedDraft = false;
      updatingDraftFromServer = true;
      try {
        draftEdit.setText("");
        draftEdit.setEnabled(true);
      } finally {
        updatingDraftFromServer = false;
      }
      historyPrefs.edit().remove(DRAFT_PREF_KEY).apply();
      updateTranscriptPanel();
    });
  }

  private void updateTranscriptPanel() {
    if (draftEdit == null || transcriptPanel == null || sendDraftButton == null || transcribeButton == null) return;
    runOnUiThread(() -> {
      String text = draftEdit.getText().toString().trim();
      transcriptPanel.setVisibility(View.VISIBLE);
      draftEdit.setEnabled(true);
      sendDraftButton.setVisibility(View.VISIBLE);
      sendDraftButton.setEnabled(!text.isEmpty() && !typedSendPending
          && manualRecoveryOffer == null && manualRecoveryAuthorized == null);
      boolean showTranscribe = !autoTranscribe && manualRecordingAvailable && !running.get();
      transcribeButton.setVisibility(showTranscribe ? View.VISIBLE : View.GONE);
      transcribeButton.setText(manualRecoveryOffer != null ? R.string.voice_manual_recovery_button
          : useWideShortLayout() ? R.string.transcribe_wide : R.string.transcribe);
      transcribeButton.setEnabled(showTranscribe && !manualTranscribePending && !manualUploadInFlight.get());
    });
  }

  private void updateReplayRow() {
    if (replayRow == null || playUserButton == null || playAnswerButton == null) return;
    runOnUiThread(() -> {
      replayRow.setVisibility(VoiceOverviewPolicy.showReplay(
          replayUserAvailable, replayAssistantAvailable) ? View.VISIBLE : View.GONE);
      playUserButton.setEnabled(replayUserAvailable);
      playAnswerButton.setEnabled(replayAssistantAvailable);
    });
  }

  private void beginStreamingPlayback(JSONObject obj, long listenerGeneration) {
    if (!connectionTracker.owns(listenerGeneration)) return;
    audioOutputFailed = false;
    String type = obj.optString("type", "audio");
    String kind = obj.optString("kind", "assistant");
    boolean user = "replay".equals(type) && "user".equals(kind);
    VoicePcmPlayerView player = user ? userPlayer : assistantPlayer;
    boolean liveAssistant = !user && "audio".equals(type);
    VoicePlaybackTarget target = new VoicePlaybackTarget(obj.optString("turn_id", ""),
        obj.optString("stream_id", ""), obj.optInt("generation", -1),
        listenerGeneration, liveAssistant);
    synchronized (playbackStateLock) {
      if (!connectionTracker.hasHello(listenerGeneration)) return;
      activePcmPlayer = player;
      activePlaybackTarget = target;
      player.startStream(true, liveAssistant, liveAssistant, target);
    }
    if (liveAssistant) setForegroundMode(ForegroundMode.BUFFERING, null);
    else setPrimaryStatus(getString(R.string.loading_replay), "");
  }

  private void handleWsAudio(byte[] pcm, long listenerGeneration) {
    VoicePlaybackTarget failed = null;
    synchronized (playbackStateLock) {
      VoicePcmPlayerView player = activePcmPlayer;
      VoicePlaybackTarget target = activePlaybackTarget;
      if (player == null || target == null || pcm == null || pcm.length == 0
          || target.connectionGeneration != listenerGeneration
          || !connectionTracker.hasHello(listenerGeneration)) return;
      if (!player.append(pcm)) {
        droppedPlaybackChunks += 1L;
        appendDiagnostic("Audio player safety buffer is full; additional audio was rejected.");
        failed = target;
      } else if (target.liveAssistant) {
        setForegroundMode(ForegroundMode.SPEAKING, null);
      }
    }
    if (failed != null) stopPlaybackTarget(failed, "player_buffer_limit", true);
  }

  private void markPlaybackRemoteEnded(JSONObject obj, long listenerGeneration) {
    boolean live;
    synchronized (playbackStateLock) {
      VoicePlaybackTarget target = activePlaybackTarget;
      if (target == null || !target.matchesEnd(obj.optString("stream_id", ""),
          obj.optInt("generation", -1), listenerGeneration,
          playbackStopHelloGeneration == listenerGeneration)) {
        appendDiagnostic("Ignored old audio end from another stream.");
        return;
      }
      VoicePcmPlayerView player = activePcmPlayer;
      if (player != null) player.endStream();
      activePcmPlayer = null;
      // Keep the target: Android may still be audibly playing after EOF.
      live = target.liveAssistant;
    }
    if (!live) showListeningState();
  }

  private void showReceiptJournalWarning(String detail) {
    appendDiagnostic(detail);
    runOnUiThread(() -> {
      if (!isDestroyed()) android.widget.Toast.makeText(this,
          R.string.playback_receipt_not_retained, android.widget.Toast.LENGTH_SHORT).show();
    });
  }

  private void applyPlaybackDisposition(JSONObject row) {
    Object status = row.opt("status");
    if (pendingPlaybackReceipts.reconcile(row.opt("turn_id"),row.opt("stream_id"),
        row.opt("generation"),status)) {
      if ("confirmed".equals(status)) appendDiagnostic("Assistant playback receipt confirmed by server.");
      else appendDiagnostic("Obsolete playback proof retired without claiming playback: "+status);
    }
    if (!pendingPlaybackReceipts.isAvailable())
      showReceiptJournalWarning("Playback receipt storage failed; proof retained for recovery.");
  }

  private void ackAssistantPlayback(VoicePlaybackTarget target) {
    // Runs on the player thread as soon as the playback-head proof is
    // captured. Synchronously persist before posting to UI or network.
    if (!pendingPlaybackReceipts.retain(target)) {
      showReceiptJournalWarning("Playback completion could not be retained; remote completion unconfirmed.");
      return;
    }
    runOnUiThread(() -> {
      if (isDestroyed()) return;
      synchronized (playbackStateLock) {
        if (activePlaybackTarget == target
            && (foregroundMode == ForegroundMode.SPEAKING
                || foregroundMode == ForegroundMode.BUFFERING)) showListeningState();
      }
      sendPendingPlaybackReceipts();
    });
  }

  private void onPlaybackStopped(VoicePlaybackTarget target) {
    if (stopPlaybackTarget(target, "user_stopped_playback", false)
        && (foregroundMode == ForegroundMode.SPEAKING
            || foregroundMode == ForegroundMode.BUFFERING)) showListeningState();
  }

  private boolean stopPlaybackTarget(VoicePlaybackTarget target, String reason, boolean stopPlayer) {
    synchronized (playbackStateLock) {
      // A callback that captured an older stream cannot clear a new player's
      // active state or its playback receipt.
      if (target == null || activePlaybackTarget != target) return false;
      VoicePcmPlayerView player = activePcmPlayer;
      activePlaybackTarget = null;
      activePcmPlayer = null;
      if (stopPlayer && player != null) player.cancelStream();
    }
    sendBoundPlaybackStop(target, reason);
    return true;
  }

  private void sendBoundPlaybackStop(VoicePlaybackTarget target, String reason) {
    WebSocket socket = webSocket;
    if (socket == null || !connectionTracker.isOpen()
        || !target.maySendStop(connectionTracker.currentGeneration(), playbackStopHelloGeneration)) {
      // An old receiver may ignore stream identity. Never fall back to its
      // generic cancel (which also cancels agent work and recording).
      appendDiagnostic("Playback stopped locally; stream-specific remote stop unavailable.");
      notifyLocalOnlyPlaybackStop(reason);
      return;
    }
    try {
      JSONObject message = new JSONObject();
      message.put("type", "stop_audio");
      message.put("playback_stop_protocol", VoicePlaybackTarget.STOP_PROTOCOL);
      message.put("turn_id", target.turnId);
      message.put("stream_id", target.streamId);
      message.put("generation", target.generation);
      message.put("connection_generation", target.connectionGeneration);
      message.put("reason", reason);
      if (socket != webSocket || !connectionTracker.owns(target.connectionGeneration)
          || !socket.send(message.toString())) {
        appendDiagnostic("Playback stopped locally; remote stop not sent.");
        notifyLocalOnlyPlaybackStop(reason);
      }
    } catch (Exception failure) {
      appendDiagnostic("Playback stopped locally; remote stop not sent.");
      notifyLocalOnlyPlaybackStop(reason);
    }
  }

  private void notifyLocalOnlyPlaybackStop(String reason) {
    if ("user_stopped_playback".equals(reason))
      runOnUiThread(() -> android.widget.Toast.makeText(this,
          R.string.playback_stop_local_only, android.widget.Toast.LENGTH_SHORT).show());
  }

  private synchronized void sendPendingPlaybackReceipts() {
    WebSocket socket = webSocket;
    long connection = connectionTracker.currentGeneration();
    if (socket == null || !connectionTracker.isOpen()
        || connection != playbackReceiptHelloGeneration
        || !java.util.Objects.equals(playbackReceiptEndpoint,getVoiceWebSocketEndpoint())) return;
    if (!pendingPlaybackReceipts.isAvailable()) {
      showReceiptJournalWarning("Playback receipt journal unavailable; no reconciliation sent.");
      return;
    }
    try {
      if (connection == playbackReceiptProtocolGeneration
          && connection != playbackReceiptSyncSentGeneration) {
        JSONArray batch = new JSONArray();
        for (VoicePlaybackTarget target : pendingPlaybackReceipts.snapshot())
          batch.put(playbackReceiptJson(target));
        JSONObject sync = new JSONObject();
        sync.put("type","playback_receipt_sync");
        sync.put("playback_receipt_protocol",1);
        sync.put("connection_generation",connection);
        sync.put("receipts",batch);
        if (socket == webSocket && connectionTracker.owns(connection)
            && connectionTracker.isOpen() && socket.send(sync.toString()))
          playbackReceiptSyncSentGeneration = connection;
        else appendDiagnostic("Playback completion retained for reconnect.");
        return;
      }
      for (VoicePlaybackTarget target : pendingPlaybackReceipts.snapshot()) {
        JSONObject receipt = playbackReceiptJson(target);
        receipt.put("type","playback_completed");
        if (socket != webSocket || !connectionTracker.owns(connection)
            || !connectionTracker.isOpen() || !socket.send(receipt.toString())) {
          appendDiagnostic("Playback completion retained for reconnect.");
          return;
        }
      }
    } catch (Exception failure) {
      appendDiagnostic("Playback completion retained for reconnect.");
    }
  }

  private static JSONObject playbackReceiptJson(VoicePlaybackTarget target) throws org.json.JSONException {
    JSONObject receipt = new JSONObject();
    receipt.put("turn_id",target.turnId);
    receipt.put("stream_id",target.streamId);
    receipt.put("generation",target.generation);
    return receipt;
  }

  private void stopPlaybackLocal(String reason) {
    synchronized (playbackStateLock) {
      if (assistantPlayer != null) assistantPlayer.cancelStream();
      if (userPlayer != null && activePcmPlayer == userPlayer) userPlayer.cancelStream();
      activePcmPlayer = null;
      activePlaybackTarget = null;
    }
  }

  private byte[] resampleToConfiguredPcm(short[] input, int count, int inputRate) {
    if (count <= 0) return new byte[0];
    int outputCount = inputRate == appConfig.sampleRate
        ? count
        : Math.max(1, (int) Math.round(count * (appConfig.sampleRate / (double) inputRate)));
    byte[] output = new byte[outputCount * 2];
    if (inputRate == appConfig.sampleRate) {
      for (int i = 0; i < count; i++) writePcm16(output, i, input[i]);
      return output;
    }
    double step = inputRate / (double) appConfig.sampleRate;
    for (int i = 0; i < outputCount; i++) {
      double source = i * step;
      int left = Math.min(count - 1, (int) Math.floor(source));
      int right = Math.min(count - 1, left + 1);
      double fraction = source - left;
      int value = (int) Math.round(input[left] * (1.0 - fraction) + input[right] * fraction);
      writePcm16(output, i, (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, value)));
    }
    return output;
  }

  private static void writePcm16(byte[] output, int sampleIndex, short value) {
    int offset = sampleIndex * 2;
    output[offset] = (byte) (value & 0xff);
    output[offset + 1] = (byte) ((value >> 8) & 0xff);
  }

  private double pcmDbfs(byte[] pcm, int len) {
    int samples = Math.max(0, len / 2);
    if (samples == 0) return -120.0;
    double sum = 0.0;
    for (int i = 0; i < samples; i++) {
      int lo = pcm[i * 2] & 255;
      int hi = pcm[i * 2 + 1];
      short value = (short) ((hi << 8) | lo);
      sum += (double) value * value;
    }
    double rms = Math.sqrt(sum / samples);
    return 20.0 * Math.log10(Math.max(1.0, rms) / 32768.0);
  }

  private static void requireLiveInputRoute(AudioRecord recorder,
      VoiceLiveCaptureFence<WebSocket> capture) {
    AudioDeviceInfo actual = recorder.getRoutedDevice();
    if (!capture.observeInputRoute(actual == null ? -1 : actual.getId(),
        actual == null ? 0 : actual.getType(), actual != null && actual.isSource())) {
      throw new IllegalStateException("Live microphone route changed or became unverified");
    }
  }

  private int readFully(AudioRecord recorder, short[] target, int wanted,
      VoiceLiveCaptureFence<WebSocket> liveCapture) {
    int filled = 0;
    VoiceCaptureReadHealth readHealth = new VoiceCaptureReadHealth();
    while (running.get() && filled < wanted) {
      if (liveCapture != null) requireLiveInputRoute(recorder, liveCapture);
      int read = recorder.read(target, filled, wanted - filled, AudioRecord.READ_BLOCKING);
      if (liveCapture != null && running.get()) requireLiveInputRoute(recorder, liveCapture);
      // Android may return ERROR_DEAD_OBJECT after a headset disconnect.
      // Never send this negative count as silence or retry it in a tight loop.
      read = readHealth.check(read, running.get());
      if (!running.get()) break;
      if (read > 0) filled += read;
      else android.os.SystemClock.sleep(15L); // bounded, non-spinning transient zero
    }
    return filled;
  }

  private void initAudioEffects(int sessionId) {
    releaseAudioEffects();
    try {
      if (AcousticEchoCanceler.isAvailable()) {
        aec = AcousticEchoCanceler.create(sessionId);
        if (aec != null) aec.setEnabled(true);
      }
    } catch (Exception ignored) {}
    try {
      if (NoiseSuppressor.isAvailable()) {
        noiseSuppressor = NoiseSuppressor.create(sessionId);
        if (noiseSuppressor != null) noiseSuppressor.setEnabled(true);
      }
    } catch (Exception ignored) {}
    try {
      if (AutomaticGainControl.isAvailable()) {
        agc = AutomaticGainControl.create(sessionId);
        if (agc != null) agc.setEnabled(true);
      }
    } catch (Exception ignored) {}
  }

  private void releaseAudioEffects() {
    try { if (aec != null) aec.release(); } catch (Exception ignored) {}
    try { if (noiseSuppressor != null) noiseSuppressor.release(); } catch (Exception ignored) {}
    try { if (agc != null) agc.release(); } catch (Exception ignored) {}
    aec = null;
    noiseSuppressor = null;
    agc = null;
  }

  private boolean hasRequiredAudioPermissions() {
    return VoiceAudioPermissionPolicy.mayCapture(
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED,
        Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(
            this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED);
  }

  private void requestMissingAudioPermissions() {
    // Only the microphone permission is required for built-in/wired/USB capture.
    // Bluetooth routing permission is optional and requested by the explicit
    // microphone picker action; a denial cannot disable the local microphone.
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
        != PackageManager.PERMISSION_GRANTED) {
      ActivityCompat.requestPermissions(this,
          new String[]{Manifest.permission.RECORD_AUDIO}, PERMISSION_REQUEST);
    }
  }

  @Override public void onRequestPermissionsResult(
      int requestCode, String[] permissions, int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode != PERMISSION_REQUEST) return;
    if (hasRequiredAudioPermissions()) {
      refreshPreferredMicrophonePreview();
      setForegroundMode(ForegroundMode.READY, null);
    } else {
      setForegroundMode(ForegroundMode.PERMISSION, null);
    }
  }

  private void registerNetworkObserver() {
    if (connectivityManager == null) return;
    networkCallback = new ConnectivityManager.NetworkCallback() {
      @Override public void onAvailable(Network network) {
        mainHandler.post(() -> {
          if (connectionWanted.get() && !connectionTracker.isOpen() && !wsConnecting.get()) {
            scheduleReconnect(connectionTracker.currentGeneration(), true);
          }
        });
      }

      @Override public void onLost(Network network) {
        mainHandler.post(() -> {
          if (connectionWanted.get() && !hasUsableNetwork()) {
            setForegroundMode(ForegroundMode.RECONNECTING, getString(R.string.detail_unavailable));
            invalidateCurrentConnection("network_lost");
          }
        });
      }
    };
    try {
      connectivityManager.registerDefaultNetworkCallback(networkCallback);
    } catch (Exception failure) {
      appendDiagnostic("Network observer unavailable: " + failure.getClass().getSimpleName());
    }
  }

  private boolean hasUsableNetwork() {
    if (connectivityManager == null) return true;
    try {
      Network network = connectivityManager.getActiveNetwork();
      NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(network);
      return capabilities != null
          && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    } catch (Exception ignored) {
      return true;
    }
  }

  private void startConnectionMonitor() {
    connectionMonitor = new Runnable() {
      @Override public void run() {
        long now = System.currentTimeMillis();
        if (connectionWanted.get() && connectionTracker.isOpen()) {
          if (connectionTracker.heartbeatStale(now, appConfig.heartbeatStaleMs)) {
            invalidateCurrentConnection("heartbeat_stale");
          } else if (running.get() && autoTranscribe && connectionTracker.mediaPathStale(now, appConfig.mediaAckStaleMs)) {
            invalidateCurrentConnection("media_confirmation_stale");
          }
        }
        updateServiceHealth();
        mainHandler.postDelayed(this, appConfig.heartbeatCheckMs);
      }
    };
    mainHandler.postDelayed(connectionMonitor, appConfig.heartbeatCheckMs);
  }

  private void setForegroundMode(ForegroundMode mode, String detailOverride) {
    if (mode == ForegroundMode.READY && !hasRequiredAudioPermissions()) {
      mode = ForegroundMode.PERMISSION;
      detailOverride = null;
    }
    foregroundMode = mode;
    int titleRes;
    int detailRes;
    switch (mode) {
      case CONNECTING:
        titleRes = R.string.status_connecting; detailRes = R.string.detail_connecting; diagnosticConnectionState = "connecting"; break;
      case VERIFYING:
        titleRes = R.string.status_checking_audio; detailRes = R.string.detail_checking_audio; diagnosticConnectionState = "connected; checking media"; break;
      case LISTENING:
        titleRes = R.string.status_listening; detailRes = R.string.detail_listening; diagnosticConnectionState = "live"; break;
      case RECORDING_LOCAL:
        titleRes = R.string.status_recording_local; detailRes = R.string.detail_recording_local; break;
      case TRANSCRIBING:
        titleRes = R.string.status_transcribing; detailRes = R.string.detail_transcribing; break;
      case THINKING:
        titleRes = R.string.status_thinking; detailRes = R.string.detail_thinking; break;
      case BUFFERING:
        titleRes = R.string.buffering_reply; detailRes = R.string.detail_buffering_reply; break;
      case SPEAKING:
        titleRes = R.string.status_speaking; detailRes = R.string.detail_speaking; break;
      case RECONNECTING:
        titleRes = R.string.status_reconnecting; detailRes = R.string.detail_reconnecting; diagnosticConnectionState = "reconnecting"; break;
      case UNAVAILABLE:
        titleRes = R.string.status_unavailable; detailRes = R.string.detail_unavailable; diagnosticConnectionState = "unavailable"; break;
      case PERMISSION:
        titleRes = R.string.status_permission; detailRes = R.string.detail_permission; break;
      case MICROPHONE_ERROR:
        titleRes = R.string.status_microphone_error; detailRes = R.string.detail_microphone_error; break;
      case AUDIO_OUTPUT_ERROR:
        titleRes = R.string.status_audio_output_error; detailRes = R.string.detail_audio_output_error; break;
      case REVIEW:
        titleRes = R.string.status_review; detailRes = R.string.detail_review; break;
      case FINISHING:
        titleRes = R.string.status_finishing; detailRes = R.string.detail_finishing; break;
      case READY:
      default:
        titleRes = R.string.status_ready; detailRes = R.string.detail_ready_text;
        diagnosticConnectionState = connectionTracker.isOpen() ? "connected" : "not connected"; break;
    }
    String title = getString(titleRes);
    String detail = detailOverride == null ? getString(detailRes) : detailOverride;
    setPrimaryStatus(title, detail);
    onVoiceClientStatus(mode.name());
  }

  private void showListeningState() {
    if (userClaimedDraft) {
      setForegroundMode(ForegroundMode.REVIEW, getString(R.string.detail_review));
      return;
    }
    if (audioOutputFailed) {
      setForegroundMode(ForegroundMode.AUDIO_OUTPUT_ERROR, null);
      return;
    }
    if (!running.get()) {
      setForegroundMode(ForegroundMode.READY, getString(R.string.detail_ready_text));
    } else if (!autoTranscribe) {
      setForegroundMode(ForegroundMode.RECORDING_LOCAL, null);
    } else if (connectionTracker.isMediaConfirmed()) {
      setForegroundMode(ForegroundMode.LISTENING, null);
    } else if (connectionTracker.isOpen()) {
      setForegroundMode(ForegroundMode.VERIFYING, null);
    } else {
      setForegroundMode(ForegroundMode.RECONNECTING, reconnectDetail());
    }
  }

  private String reconnectDetail() {
    long last = connectionTracker.lastMediaAckMs();
    if (last <= 0L) return getString(R.string.detail_reconnecting);
    long seconds = Math.max(0L, (System.currentTimeMillis() - last) / 1000L);
    return getResources().getQuantityString(R.plurals.reconnect_media_age, (int) Math.min(Integer.MAX_VALUE, seconds), seconds);
  }

  private void setPrimaryStatus(String title, String detail) {
    runOnUiThread(() -> {
      String clean = detail == null ? "" : detail.trim();
      boolean actionableDetail = foregroundMode == ForegroundMode.CONNECTING
          || foregroundMode == ForegroundMode.VERIFYING
          || foregroundMode == ForegroundMode.RECONNECTING
          || foregroundMode == ForegroundMode.UNAVAILABLE
          || foregroundMode == ForegroundMode.PERMISSION
          || foregroundMode == ForegroundMode.REVIEW
          || foregroundMode == ForegroundMode.MICROPHONE_ERROR
          || foregroundMode == ForegroundMode.AUDIO_OUTPUT_ERROR;
      statusView.setText(title);
      statusDetailView.setText(actionableDetail ? clean : "");
      statusDetailView.setVisibility(actionableDetail && !clean.isEmpty() ? View.VISIBLE : View.GONE);
    });
  }

  private String foregroundTitle() {
    return statusView == null ? getString(R.string.status_ready) : statusView.getText().toString();
  }

  private String diagnosticsStateText() {
    long last = connectionTracker.lastMediaAckMs();
    String age = last <= 0L
        ? getString(R.string.diagnostics_never)
        : getResources().getQuantityString(
            R.plurals.diagnostics_media_age,
            (int) Math.min(Integer.MAX_VALUE, Math.max(0L, (System.currentTimeMillis() - last) / 1000L)),
            Math.max(0L, (System.currentTimeMillis() - last) / 1000L));
    String mic = currentMicrophoneLabel.isEmpty()
        ? getString(R.string.microphone_unknown)
        : currentMicrophoneLabel;
    return getString(R.string.diagnostics_state,
        diagnosticConnectionState,
        mic,
        currentInputDbfs,
        droppedLiveFrames,
        droppedPlaybackChunks,
        age);
  }

  private void appendDiagnostic(String message) {
    String line = "[" + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date())
        + "] " + message + "\n";
    synchronized (diagnosticLock) {
      diagnosticText = ConnectionPolicy.boundedDiagnostics(
          diagnosticText, line, appConfig.diagnosticsMaxChars);
    }
  }

  private void loadConversationHistory() {
    String saved = historyPrefs.getString(HISTORY_PREF_KEY, "");
    if (saved == null || saved.trim().isEmpty()) {
      conversationTextModel.replaceHistory("", "", "");
    } else {
      conversationTextModel.replaceHistory(saved, "", "");
    }
    renderConversationText();
  }

  private void replaceConversationHistory(JSONArray turns, long listenerGeneration) {
    StringBuilder rendered = new StringBuilder();
    String lastUser = "";
    String lastAssistant = "";
    String draftTurn = "";
    String draftText = "";
    boolean draftRequiresReview = false;
    boolean draftIncomplete = false;
    String draftRecoveryOrigin = "";
    boolean draftUserAudio = false;
    String userAudioTurn = "";
    String assistantAudioTurn = "";
    if (turns != null) {
      for (int i = 0; i < turns.length(); i++) {
        JSONObject turn = turns.optJSONObject(i);
        if (turn == null) continue;
        String turnId = turn.optString("turn_id", "");
        String user = turn.optString("user", "").trim();
        String assistant = turn.optString("assistant", "").trim();
        String status = turn.optString("status", "");
        if ("draft".equals(status)) {
          // Match the server: only the latest conversational intent may
          // be restored. An older draft superseded by a later turn is history.
          if (VoiceReviewSafetyPolicy.isRestorableDraft(status, i, turns.length())
              && (!manualRecordingRelevant() || VoiceManualUploadIdentity.matchesWholeRecordingFinal(
                  historyPrefs.getString(MANUAL_UPLOAD_ID_PREF_KEY, ""),
                  historyPrefs.getString(MANUAL_UPLOAD_SHA_PREF_KEY, ""),
                  turn.optString("manual_upload_id", ""), turn.optString("manual_audio_sha256", ""), true,
                  turn.opt("manual_asr_complete"),turn.opt("turn_id")))) {
            if (manualRecoveryAuthorized != null
                && !manualRecoveryAuthorized.turn.equals(turn.opt("manual_recovery_origin_turn_id")))
              continue;
            draftTurn = turnId;
            draftRecoveryOrigin = turn.optString("manual_recovery_origin_turn_id", "");
            draftText = turn.optString("recognized_text", user).trim();
            draftRequiresReview = VoiceReviewSafetyPolicy.isUnsubmittedReviewDraft(
                status, turn.optBoolean("requires_review", false));
            draftIncomplete = VoiceReviewSafetyPolicy.isIncompleteRecognition(turn.opt("asr_incomplete"));
            draftUserAudio = turn.optBoolean("has_user_audio", false);
          }
          continue;
        }
        if (!user.isEmpty()) {
          rendered.append("You\n").append(user).append("\n\n");
          lastUser = turnId;
        }
        if (!assistant.isEmpty()) {
          rendered.append("Agent\n").append(assistant).append("\n\n");
          lastAssistant = turnId;
        }
        if (turn.optBoolean("has_user_audio", false)) {
          userAudioTurn = turnId;
        }
        if (turn.optBoolean("has_assistant_audio", false)) {
          assistantAudioTurn = turnId;
        }
      }
    }
    String finalRendered = rendered.length() == 0
        ? getString(R.string.empty_conversation)
        : rendered.toString();
    String finalLastUser = lastUser;
    String finalLastAssistant = lastAssistant;
    String finalDraftTurn = draftTurn;
    String finalDraftText = draftText;
    String finalDraftRecoveryOrigin = draftRecoveryOrigin;
    boolean finalDraftRequiresReview = draftRequiresReview;
    boolean finalDraftIncomplete = draftIncomplete;
    String finalUserAudioTurn = VoiceReviewSafetyPolicy.reviewAudioTurn(
        draftTurn, draftUserAudio, userAudioTurn);
    String finalAssistantAudioTurn = assistantAudioTurn;
    runOnUiThread(() -> {
      // A history message can already be queued when its socket is replaced.
      if (!connectionTracker.owns(listenerGeneration) || !connectionTracker.isOpen()) return;
      conversationTextModel.replaceHistory(finalRendered, finalLastUser, finalLastAssistant);
      String priorSpeechTurn = pendingTurnId;
      pendingTurnId = finalDraftTurn;
      latestUserTurnId = finalUserAudioTurn;
      latestAssistantTurnId = finalAssistantAudioTurn;
      replayUserAvailable = !finalUserAudioTurn.isEmpty();
      replayAssistantAvailable = !finalAssistantAudioTurn.isEmpty();
      if (!finalDraftTurn.isEmpty()) {
        speechDraftVisible = true;
        if (userClaimedDraft && !priorSpeechTurn.isEmpty()
            && !priorSpeechTurn.equals(finalDraftTurn)
            && !priorSpeechTurn.equals(finalDraftRecoveryOrigin)) {
          // This is a DIFFERENT server speech draft; do not attach an old
          // human edit to a new turn after reconnect.
          userClaimedDraft = false;
        }
        if (!userClaimedDraft) {
          updatingDraftFromServer = true;
          try {
            draftEdit.setText(finalDraftText);
            draftEdit.setSelection(draftEdit.length());
          } finally {
            updatingDraftFromServer = false;
          }
        }
        conversationTextModel.setLiveUser(finalDraftTurn,
            userClaimedDraft ? draftEdit.getText().toString().trim() : finalDraftText);
        setForegroundMode(ForegroundMode.REVIEW, finalDraftIncomplete
            ? getString(R.string.voice_incomplete_recognition_review_required)
            : finalDraftRequiresReview ? getString(R.string.voice_restored_review_required) : null);
      } else {
        // An edited speech partial can exist even before the server has a
        // final turn ID; keep that human text instead of replacing it.
        if (!userClaimedDraft) speechDraftVisible = false;
        String localDraft = historyPrefs.getString(DRAFT_PREF_KEY, "");
        if (!userClaimedDraft && localDraft != null
            && !localDraft.equals(draftEdit.getText().toString())) {
          updatingDraftFromServer = true;
          try {
            draftEdit.setText(localDraft);
            draftEdit.setSelection(draftEdit.length());
          } finally {
            updatingDraftFromServer = false;
          }
        }
      }
      persistAndRenderConversation();
      updateTranscriptPanel();
      updateReplayRow();
      // History restores state only. It never grants new Send authority.
    });
  }

  private void renderConversationText() {
    if (conversationView == null || conversationScrollView == null) return;
    runOnUiThread(() -> {
      boolean followLatest = !conversationScrollInitialized || conversationPinnedToLatest;
      String rendered = conversationTextModel.render(getString(R.string.empty_conversation));
      if (rendered.length() > appConfig.historyCacheMaxChars) {
        rendered = rendered.substring(rendered.length() - appConfig.historyCacheMaxChars);
      }
      conversationView.setText(rendered);
      if (followLatest) scrollConversationToLatest();
      else conversationScrollView.post(this::updateLatestButtonVisibility);
    });
  }

  private boolean isConversationAtLatest() {
    if (conversationScrollView == null || conversationScrollView.getChildCount() == 0) return true;
    View child = conversationScrollView.getChildAt(0);
    int remaining = child.getBottom() - (conversationScrollView.getScrollY() + conversationScrollView.getHeight());
    return remaining <= dp(48);
  }

  private void updateLatestButtonVisibility() {
    if (latestButton == null || conversationScrollView == null) return;
    boolean scrollable = conversationScrollView.canScrollVertically(-1)
        || conversationScrollView.canScrollVertically(1);
    latestButton.setVisibility(scrollable ? View.VISIBLE : View.GONE);
  }

  private void scrollConversationToLatest() {
    if (conversationScrollView == null || conversationView == null) return;
    conversationProgrammaticScroll = true;
    conversationPinnedToLatest = true;
    ViewTreeObserver observer = conversationScrollView.getViewTreeObserver();
    final ViewTreeObserver.OnPreDrawListener[] holder = new ViewTreeObserver.OnPreDrawListener[1];
    holder[0] = () -> {
      ViewTreeObserver current = conversationScrollView.getViewTreeObserver();
      if (current.isAlive()) current.removeOnPreDrawListener(holder[0]);
      forceConversationBottom();
      conversationScrollView.post(() -> {
        forceConversationBottom();
        conversationScrollInitialized = true;
        conversationProgrammaticScroll = false;
        conversationPinnedToLatest = isConversationAtLatest();
        updateLatestButtonVisibility();
      });
      return true;
    };
    observer.addOnPreDrawListener(holder[0]);
    conversationScrollView.requestLayout();
    conversationScrollView.invalidate();
  }

  private void forceConversationBottom() {
    if (conversationScrollView == null || conversationScrollView.getChildCount() == 0) return;
    View child = conversationScrollView.getChildAt(0);
    int viewport = conversationScrollView.getHeight()
        - conversationScrollView.getPaddingTop() - conversationScrollView.getPaddingBottom();
    int target = Math.max(0, child.getHeight() - Math.max(0, viewport));
    conversationScrollView.scrollTo(0, target);
  }

  private void persistAndRenderConversation() {
    historyPrefs.edit().putString(HISTORY_PREF_KEY, conversationTextModel.confirmedText()).apply();
    renderConversationText();
  }

  private String buildLabel() {
    try {
      String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
      return getString(R.string.app_name) + " " + (version == null ? "" : version);
    } catch (Exception ignored) {
      return getString(R.string.app_name);
    }
  }

  private static String enc(String value) throws Exception {
    return URLEncoder.encode(value == null ? "" : value, "UTF-8");
  }

  private int dp(int value) {
    return Math.round(value * getResources().getDisplayMetrics().density);
  }

  @Override protected void onStart() {
    super.onStart();
    connectionWanted.set(true);
    if (hasUsableNetwork() && !connectionTracker.isOpen()) connectWebSocket();
  }

  @Override protected void onStop() {
    captureStartPending = false;
    if (running.get()) stopSession();
    connectionWanted.set(false);
    final long backgroundGeneration = connectionTracker.currentGeneration();
    mainHandler.postDelayed(() -> {
      if (connectionTracker.shouldCloseAfterBackground(backgroundGeneration, connectionWanted.get()))
        closeCurrentSocket("app_backgrounded", true);
    }, 300L);
    super.onStop();
  }

  @Override protected void onDestroy() {
    running.set(false);
    if (mainHandler != null) mainHandler.removeCallbacksAndMessages(null);
    stopPlaybackLocal("activity_destroyed");
    closeCurrentSocket("activity_destroyed", true);
    if (connectivityManager != null && networkCallback != null) {
      try { connectivityManager.unregisterNetworkCallback(networkCallback); } catch (Exception ignored) {}
    }
    releaseAudioEffects();
    try { if (wsClient != null) wsClient.dispatcher().executorService().shutdown(); } catch (Exception ignored) {}
    super.onDestroy();
  }
}
