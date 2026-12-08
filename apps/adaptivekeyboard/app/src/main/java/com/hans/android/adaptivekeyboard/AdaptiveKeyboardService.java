package com.hans.android.adaptivekeyboard;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.view.inputmethod.SurroundingText;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.Map;
import java.util.HashMap;
import java.util.Collections;

/** A stand-alone German QWERTZ IME. No network use outside the explicit GIF panel. */
public final class AdaptiveKeyboardService extends InputMethodService {
    private static final int BG=0xff18212a, KEY=0xff303e4b, PRESSED=0xff406179, TEXT=Color.WHITE;
    private static AdaptiveKeyboardService active;
    private final Handler handler = new Handler(Looper.getMainLooper());
    // Never queue a user-initiated send behind background thumbnail downloads.
    private final ExecutorService network = Executors.newFixedThreadPool(3);
    private final ExecutorService searchWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService sendWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService languageWorker = Executors.newSingleThreadExecutor(r -> {
        Thread t=new Thread(r,"keyboard-offline-language-model");t.setDaemon(true);return t;
    });
    // At most one running and one queued neural task: stale text cannot pile up.
    private final ThreadPoolExecutor neuralWorker=new ThreadPoolExecutor(1,1,0L,
        TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(1),r -> {
            Thread t=new Thread(r,"keyboard-neural-predict");t.setDaemon(true);return t;
        },new ThreadPoolExecutor.DiscardOldestPolicy());
    // Cheap word ranking must never run on the UI/input thread either.
    private final ThreadPoolExecutor fastPredictWorker=new ThreadPoolExecutor(1,1,0L,
        TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(1),r -> {
            Thread t=new Thread(r,"keyboard-personal-predict");t.setDaemon(true);return t;
        },new ThreadPoolExecutor.DiscardOldestPolicy());
    private Runnable scheduledSnapshot,scheduledNeural,scheduledPendingControls;
    private final java.util.ArrayList<TextView> letterViews=new java.util.ArrayList<>(40);
    private final java.util.ArrayList<String> letterNames=new java.util.ArrayList<>(40);
    private volatile int observedRevision=0;
    private long uiKeyTotalNs,uiKeyMaxNs,uiCommitTotalNs,uiCommitMaxNs;
    private int uiKeyCount,uiSelectionUpdates,uiSnapshotCount;
    private int lastCandidateRevision=-1;
    private long uiSnapshotTotalNs,uiSnapshotMaxNs;
    private static final int REFRESH_DELAY_MS=55;
    // The selected local model is acquired separately from the APK and remains CPU-local.
    private final GemmaEngine localEngine=new GemmaEngine();
    private final GemmaPrompt.Session promptSession=new GemmaPrompt.Session();
    private volatile NeuralPredictionMode neuralMode=NeuralPredictionMode.CLASSIC;
    private LocalModelStore localModelStore;
    private Runnable localModelReady;
    private volatile long localModelEpoch;
    private volatile GermanCaseModel germanCaseModel;
    private volatile int predictionRevision=0;
    private boolean manualShiftPending=false;
    private final ShiftController shiftController=new ShiftController();
    private TextView shiftKeyView;
    private List<String> lastRankedSuggestionWords=Collections.emptyList();
    private String lastSuggestionPrefix="",lastSuggestionBefore="";
    private final android.util.LruCache<String,byte[]> previewCache =
        new android.util.LruCache<String,byte[]>(5_000_000) {
            @Override protected int sizeOf(String key,byte[] value) {return value.length;}
        };
    private volatile PredictionModel predictions;
    private volatile PhraseTable englishPhrases,germanPhrases;
    private volatile SentenceAssociations englishSemantics;
    // Preserve user events occurring while the private DB snapshot is loading.
    private boolean modelCatchupEnabled=false;
    private boolean initialHistoryReady=false;
    private final java.util.concurrent.CountDownLatch personalHistoryGate=
        new java.util.concurrent.CountDownLatch(1);
    private Runnable pendingHeavyInstall;
    private final java.util.ArrayList<java.util.function.Consumer<PredictionModel>>
        modelCatchup=new java.util.ArrayList<>();
    private LearningDatabase database;
    private LinearLayout root, suggestionRow, toolbar, keys, panel, secondSuggestionRow;
    private FrameLayout detailFrame;
    private TextView activeSpaceKey;
    private SpaceSwipe spaceSwipe;
    private CursorNavigator.Gesture spaceCursor;
    private Runnable spaceHold;
    private float spaceDownX, spaceLatestX;
    private int spacePointerId=MotionEvent.INVALID_POINTER_ID;
    private int spaceMovedLeft,spaceMovedRight;
    private long spaceCaptureNs,spaceMoveTotalNs,spaceMoveMaxNs;
    private int spaceMoveCount;
    private boolean spaceDragged;
    private final TextView[] suggestions=new TextView[SuggestionSlots.COUNT];
    private final String[] visibleWords=new String[SuggestionSlots.COUNT];
    private final String[] wordActions=new String[SuggestionSlots.COUNT];
    private String mode="letters",layoutBeforeGif="letters";
    private LinearLayout gifPane;
    private EditText gifField;
    private InputConnection gifConnection,gifHost;
    private TextView providerButton;
    private ClipboardManager clipboardManager;
    private final ClipboardManager.OnPrimaryClipChangedListener clipListener=this::clipboardChanged;
    private String lastClipboardText;
    private long lastClipboardTime=-1,skippedClipboardTime=-1;
    private int clipboardRevision;
    private TextView gifStatus;
    private LinearLayout gifResults;
    private ScrollView gifScroll;
    private String gifProvider="reactions", gifRating="r";
    private int gifOffset=0, gifGridCells=0;
    private int gifPreviewsExpected, gifPreviewsLoaded, gifPreviewsFailed;
    private boolean shift=true,caps=false,sensitive=false,privateMode=false;
    private EditorInfo info;
    private EditorPolicy.Kind editorKind=EditorPolicy.Kind.PROSE;
    private volatile TokenHistory tokenHistory=new TokenHistory();
    private final SymbolSequenceHistory symbolRun=new SymbolSequenceHistory();
    private boolean tokenHistoryReady=false;
    private static final class TokenChange {
        final TokenHistory.Event event;
        final int delta;
        TokenChange(TokenHistory.Event event,int delta) {this.event=event;this.delta=delta;}
    }
    private final java.util.ArrayList<TokenChange> tokenCatchup=new java.util.ArrayList<>();
    private int searchRevision=0;
    private final TypedWordDraft draft=new TypedWordDraft();
    private final SuggestionSpacing selectionSpacing=new SuggestionSpacing();
    // Track only the last manual punctuation token, not the surrounding text.
    private String spacingPendingSymbol="";
    private TextContext savedDraftContext;
    private PredictionModel.Event savedDraftEvent;
    private PredictionModel.Event recentEvent;
    private String recentSurface="";
    private long recentAt=0;
    private Runnable backspaceRepeat;

    @Override public void onCreate() {
        super.onCreate();active=this;
        PredictionTimings.clear();
        predictions=new PredictionModel();database=new LearningDatabase(this);
        neuralMode=readNeuralMode();
        localModelStore=LocalModelStore.get(this);
        localModelReady=()->handler.post(()->{if(active==this)refreshSuggestions();});
        localModelStore.addReadyListener(localModelReady);
        if(neuralEnabled())localModelStore.ensure();
        TokenHistory loadedTokens=new TokenHistory();
        database.restoreTokensAsync(loadedTokens,() -> handler.post(() -> {
            if(active!=this)return;
            java.util.IdentityHashMap<TokenHistory.Event,TokenHistory.Event> replayed=
                new java.util.IdentityHashMap<>();
            for(TokenChange change:tokenCatchup) {
                if(change.delta>0)replayed.put(change.event,
                    loadedTokens.learn(change.event.before,change.event.next));
                else loadedTokens.undo(replayed.get(change.event));
            }
            tokenCatchup.clear();
            tokenHistory=loadedTokens;tokenHistoryReady=true;
            refreshSuggestions();
            android.util.Log.i("KontextTastatur","Personal word transitions ready");
        }));
        // Restore the owner's actual typing history first, without waiting for
        // the large generic dictionaries or neural model preparation.
        modelCatchupEnabled=true;
        PredictionModel ownerHistory=new PredictionModel();
        database.restoreAsync(ownerHistory,() -> {
            CommonLexiconCase.seed(ownerHistory);
            handler.post(() -> {
                if(active!=this)return;
                for(java.util.function.Consumer<PredictionModel> event:modelCatchup)
                    event.accept(ownerHistory);
                modelCatchup.clear();
                modelCatchupEnabled=false;
                predictions=ownerHistory;
                initialHistoryReady=true;
                personalHistoryGate.countDown();
                refreshSuggestions();
                android.util.Log.i("KontextTastatur","Personal history and starter vocabulary ready");
                if(pendingHeavyInstall!=null){
                    Runnable install=pendingHeavyInstall;pendingHeavyInstall=null;
                    install.run();
                }
            });
        });
        // Generic dictionaries load AFTER the owner's personal statistics;
        // otherwise decompression and lexicon indexing compete with the only
        // learning data the owner actually wants to see immediately.
        languageWorker.execute(() -> {
            try{personalHistoryGate.await();}
            catch(InterruptedException stop){Thread.currentThread().interrupt();return;}
            if(active!=this)return;
            englishPhrases=loadPhraseTable("en");
            germanPhrases=loadPhraseTable("de");
            try(java.io.InputStream semanticAsset=getAssets().open("en_sentence_assoc.scx")) {
                englishSemantics=new SentenceAssociations(semanticAsset);
            } catch(Exception problem) {
                android.util.Log.w("KontextTastatur","Optional sentence association data unavailable",problem);
            }
            handler.post(() -> {if(active==this)refreshSuggestions();});
            // The lower row is LFM-only. Do not initialize the superseded
            // tiny neural models or use them to populate either row.
            GermanCaseModel caseModel=null;
            try(java.io.InputStream caseStream=getAssets().open("de_word_case.gcase")) {
                caseModel=new GermanCaseModel(caseStream);
            } catch(Exception ex) {
                android.util.Log.e("KontextTastatur","German corpus capitalization unavailable",ex);
            }
            final GermanCaseModel caseReady=caseModel;
            handler.post(() -> {
                if(active!=this)return;
                germanCaseModel=caseReady;
                refreshSuggestions();
            });
            PredictionModel readyPredictor=new PredictionModel();
            loadLexicon(readyPredictor,"de_lexicon.json","de");
            loadLexicon(readyPredictor,"en_lexicon.json","en");
            readyPredictor.prepareForUse();
            BaselineNgrams loaded=new BaselineNgrams();
            for(String language:new String[]{"de","en"}) {
                if(Thread.currentThread().isInterrupted())return;
                try(java.io.InputStream stream=getAssets().open(language+"_next_words.ngram")) {
                    loaded.load(stream,language);
                } catch(Exception ex) {
                    android.util.Log.e("KontextTastatur","Offline next-word baseline load failed "+language,ex);
                }
            }
            readyPredictor.setBaselineNgrams(loaded);
            handler.post(() -> {
                if(active!=this)return;
                Runnable install=() -> {
                    if(active!=this)return;
                    // All earlier writes precede this read on the disk executor.
                    // Events after this marker are replayed exactly once.
                    modelCatchupEnabled=true;
                    modelCatchup.clear();
                    database.restoreAsync(readyPredictor,() -> handler.post(() -> {
                        if(active!=this)return;
                        for(java.util.function.Consumer<PredictionModel> action:modelCatchup)
                            action.accept(readyPredictor);
                        modelCatchup.clear();modelCatchupEnabled=false;
                        predictions=readyPredictor;
                        refreshSuggestions();
                        android.util.Log.i("KontextTastatur","Offline language model ready: "+
                            loaded.size()+" ngrams, "+readyPredictor.size()+" words");
                        if(caseReady!=null)android.util.Log.i("KontextTastatur",
                            "Offline German context casing ready: "+caseReady.wordCount());
                    }));
                };
                if(initialHistoryReady)install.run();
                else pendingHeavyInstall=install;
            });
        });
        refreshSettings();
        clipboardManager=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(clipboardManager!=null)clipboardManager.addPrimaryClipChangedListener(clipListener);
    }
    @Override public void onDestroy() {
        predictionRevision++;localModelEpoch++;promptSession.clear();
        selectionSpacing.clear();
        spacingPendingSymbol="";
        finishTypedDraft();
        if(clipboardManager!=null)clipboardManager.removePrimaryClipChangedListener(clipListener);
        closeGifField();
        searchRevision++; handler.removeCallbacksAndMessages(null);
        cancelSpaceGesture();
        network.shutdownNow();
        searchWorker.shutdownNow();
        sendWorker.shutdownNow();
        personalHistoryGate.countDown();
        languageWorker.shutdownNow();
        // The worker owns the native handle. Run disposal after any active
        // inference, without blocking Android's service-destruction thread.
        if(localModelStore!=null&&localModelReady!=null)localModelStore.removeReadyListener(localModelReady);
        neuralWorker.execute(localEngine::close);
        neuralWorker.shutdown();
        fastPredictWorker.shutdownNow();
        germanCaseModel=null;
        englishPhrases=null;germanPhrases=null;englishSemantics=null;
        modelCatchup.clear();modelCatchupEnabled=false;
        tokenCatchup.clear();tokenHistoryReady=false;
        pendingHeavyInstall=null;initialHistoryReady=false;
        if(database!=null) database.close();
        if(active==this) active=null;
        super.onDestroy();
    }
    public static void refreshSettings() {
        if(active!=null) {
            boolean next=active.getSharedPreferences("keyboard_settings",0).getBoolean("incognito",false);
            NeuralPredictionMode nextMode=active.readNeuralMode();
            if(next!=active.privateMode||nextMode!=active.neuralMode){
                active.localModelEpoch++;active.promptSession.clear();active.predictions.clearPersonalContext();
                active.neuralWorker.execute(active.localEngine::clear);
            }
            active.privateMode=next;active.neuralMode=nextMode;
            if(active.localModelStore!=null&&active.neuralEnabled())active.localModelStore.ensure();
            if(!active.neuralEnabled()){
                active.localModelEpoch++;active.promptSession.clear();
                active.neuralWorker.execute(active.localEngine::close);
            }
            active.refreshSuggestions();
        }
    }
    public static void clearLearning(Context c) {
        if(active!=null) {
            active.draft.reset();active.clearSavedDraft();
            active.selectionSpacing.clear();active.spacingPendingSymbol="";
            active.localModelEpoch++;active.promptSession.clear();
            active.neuralWorker.execute(active.localEngine::clear);
            active.predictions.clearLearningData();
            active.tokenHistory=new TokenHistory();
            active.symbolRun.clear();
            active.tokenCatchup.clear();
            if(active.modelCatchupEnabled)
                active.modelCatchup.add(PredictionModel::clearLearningData);
            active.recentEvent=null;
            active.database.clearLearning();
            active.refreshSuggestions();
        } else {
            new LearningDatabase(c).clearLearning();
        }
    }
    private PhraseTable loadPhraseTable(String language) {
        try(java.io.InputStream in=getAssets().open(language+"_phrase_pairs.ngram")) {
            return new PhraseTable(in,language);
        } catch(java.io.IOException ex) {
            android.util.Log.e("KontextTastatur","Phrase table unavailable: "+language,ex);
            return null;
        }
    }
    private void loadLexicon(PredictionModel target,String name,String language) {
        try (java.io.InputStream in=getAssets().open(name)) {
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            byte[] b=new byte[8192];int n;
            while((n=in.read(b))!=-1)out.write(b,0,n);
            JSONArray ws=new JSONObject(out.toString("UTF-8")).getJSONArray("words");
            for(int i=0;i<ws.length();i++)target.addBaseWord(ws.getString(i),i,language);
        } catch(Exception e) {android.util.Log.e("KontextTastatur","Lexicon load failed: "+language,e);}
    }
    private boolean editorWantsCapitalization() {
        if(info==null)return false;
        int flags=info.inputType & (InputType.TYPE_TEXT_FLAG_CAP_SENTENCES |
            InputType.TYPE_TEXT_FLAG_CAP_WORDS | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        if(flags==0)return false;
        InputConnection ic=typingConnection();
        return ic!=null && ic.getCursorCapsMode(flags)!=0;
    }
    private void synchronizeShift() {
        shift=shiftController.active();caps=shiftController.locked();
        manualShiftPending=shiftController.manual();
        updateShiftLabels();
    }
    /** Update only letter labels, never rebuild the complete keyboard on shift. */
    private void updateShiftLabels() {
        for(int i=0;i<letterViews.size();i++) {
            String original=letterNames.get(i);
            String label=(shift||caps)?(original.equals("ß")?"ẞ":
                original.toUpperCase(Locale.GERMAN)):original;
            TextView key=letterViews.get(i);
            if(!label.contentEquals(key.getText()))key.setText(label);
            String favorite=KeyPriority.favorite(original,shift||caps);
            if(favorite!=null)key.setContentDescription(label+
                "; lange halten für "+favorite+"; nach oben für weitere Sonderzeichen");
        }
        if(shiftKeyView!=null) {
            shiftKeyView.setText(caps?"⇪":"⇧");
            shiftKeyView.setBackground(background(shift?PRESSED:KEY));
            shiftKeyView.setContentDescription(caps?"Feststelltaste an; erneut tippen zum Ausschalten":
                shift?"Umschalttaste aktiv; nächstes Wort groß":"Umschalttaste; zweimal für Feststelltaste");
        }
    }
    private void restyleCurrentPredictions() {
        if(!KeyboardLayoutPolicy.predictsIn(mode))return;
        int rev=predictionRevision;
        if(lastCandidateRevision==rev)
            updateSuggestionButtons(lastRankedSuggestionWords,lastSuggestionPrefix,
                lastSuggestionBefore,false,rev);
    }
    /** Uses already available surrounding text; no editor IPC round trip. */
    private void updateAutoShiftFromText(String before) {
        if(!KeyboardLayoutPolicy.predictsIn(mode))return;
        int flags=gifField!=null || info==null?0:info.inputType;
        boolean charCaps=(flags & InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)!=0;
        boolean wordCaps=(flags & InputType.TYPE_TEXT_FLAG_CAP_WORDS)!=0 &&
            (before.isEmpty() || Character.isWhitespace(before.charAt(before.length()-1)));
        boolean sentenceCaps=TextContext.fromBeforeCursor(before).prefix.isEmpty() &&
            WordCase.sentenceStart(before);
        boolean desired=EditorPolicy.allowsAutoShift(typingKind()) &&
            (charCaps || wordCaps || sentenceCaps);
        ShiftController.Mode old=shiftController.mode();
        shiftController.automatic(desired);
        if(old!=shiftController.mode()) {
            synchronizeShift();
            restyleCurrentPredictions();
        }
    }
    private boolean neuralEnabled() {
        return getSharedPreferences("keyboard_settings",0).getBoolean("neural_predictions",true);
    }
    private NeuralPredictionMode readNeuralMode(){
        return NeuralPredictionMode.fromStored(getSharedPreferences("keyboard_settings",0)
            .getString(NeuralPredictionMode.PREFERENCE,""));
    }
    private int dp(float v) {return (int)(getResources().getDisplayMetrics().density*v+0.5f);}
    private GradientDrawable background(int color) {
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(6));return d;
    }

    @Override public View onCreateInputView() {
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(3),dp(4),dp(3),dp(6));root.setBackgroundColor(BG);
        closeGifField();
        gifPane=new LinearLayout(this);
        gifPane.setOrientation(LinearLayout.VERTICAL);
        gifPane.setVisibility(View.GONE);
        root.addView(gifPane,new LinearLayout.LayoutParams(-1,-2));
        suggestionRow=new LinearLayout(this);suggestionRow.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(suggestionRow,new LinearLayout.LayoutParams(-1,dp(44)));
        for(int i=0;i<3;i++) {
            final int pos=i;
            TextView v=button("",16,0xff22323d,42);
            v.setTextColor(i==1?0xffffd57b:TEXT); v.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(42),1);p.setMargins(dp(2),0,dp(2),0);
            suggestionRow.addView(v,p);suggestions[i]=v;
            v.setOnClickListener(w -> clickWordSlot(pos));
        }
        // Both rows contain three independent single-token recommendations.
        // Keep the existing lower-row container for URI/email shortcuts.
        detailFrame=new FrameLayout(this);
        secondSuggestionRow=new LinearLayout(this);
        secondSuggestionRow.setGravity(Gravity.CENTER_VERTICAL);
        detailFrame.addView(secondSuggestionRow,new FrameLayout.LayoutParams(-1,dp(44)));
        for(int index=0;index<3;index++) {
            final int slot=index+3;
            TextView choice=button("",16,0xff24313c,42);
            choice.setTextColor(index==1?0xffffd57b:TEXT);
            choice.setSingleLine(true);
            choice.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(42),1);
            params.setMargins(dp(2),0,dp(2),0);
            secondSuggestionRow.addView(choice,params);
            suggestions[slot]=choice;
            choice.setOnClickListener(v -> clickWordSlot(slot));
        }
        root.addView(detailFrame,new LinearLayout.LayoutParams(-1,dp(44)));
        toolbar=new LinearLayout(this);toolbar.setGravity(Gravity.CENTER);
        root.addView(toolbar,new LinearLayout.LayoutParams(-1,dp(37)));
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setVisibility(View.GONE);
        root.addView(panel,new LinearLayout.LayoutParams(-1,-2));
        keys=new LinearLayout(this);keys.setOrientation(LinearLayout.VERTICAL);
        root.addView(keys,new LinearLayout.LayoutParams(-1,-2));
        renderToolbar();renderKeyboard();
        if(!typingSensitive() && !privateMode) {
            updateSuggestionButtons(Collections.emptyList(),"","",false,predictionRevision);
        }
        refreshSuggestions();
        return root;
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(level>=android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW &&
           level!=android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN &&
           !neuralWorker.isShutdown()){
            localModelEpoch++;promptSession.clear();
            neuralWorker.execute(localEngine::close);
        }
    }
    @Override public void onStartInput(EditorInfo attribute, boolean restarting) {
        super.onStartInput(attribute,restarting);
        // Android can replace the connection to the same focused editor while
        // an IME-owned search field or clipboard list is in use.
        boolean sameIdentity=info!=null && attribute!=null && info.fieldId==attribute.fieldId &&
            java.util.Objects.equals(info.fieldName,attribute.fieldName) &&
            java.util.Objects.equals(info.packageName,attribute.packageName);
        boolean nextSensitive=isPrivateField(attribute);
        EditorPolicy.Kind nextKind=EditorPolicy.classify(attribute==null?0:attribute.inputType,
            attribute==null?0:attribute.imeOptions);
        boolean sameField=restarting && sameIdentity && info.inputType==attribute.inputType &&
            editorKind==nextKind && sensitive==nextSensitive;
        if(!sameField) {
            localModelEpoch++;promptSession.clear();
            predictions.clearPersonalContext();
            neuralWorker.execute(localEngine::clear);
            selectionSpacing.clear();spacingPendingSymbol="";
            symbolRun.clear();
            if(!sameIdentity || !nextSensitive)finishTypedDraft();
            draft.reset();
            if(!sameIdentity || nextSensitive)clearSavedDraft();
        }
        cancelSpaceGesture();
        info=attribute;sensitive=nextSensitive;editorKind=nextKind;
        recentEvent=null;
        if(sameField) {
            if(gifField!=null)gifHost=getCurrentInputConnection();
            refreshSuggestions();
            return;
        }
        closeGifField();
        clipboardRevision++;
        int cls = attribute == null ? 0 : attribute.inputType & InputType.TYPE_MASK_CLASS;
        mode = (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE ||
            cls == InputType.TYPE_CLASS_DATETIME) ? "numbers" : "letters";
        boolean initialCaps=attribute!=null && EditorPolicy.allowsAutoShift(editorKind) &&
            (attribute.initialCapsMode!=0 ||
             (attribute.inputType & InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)!=0);
        shiftController.reset(initialCaps);
        shift=shiftController.active();caps=false;manualShiftPending=false;
        lastRankedSuggestionWords=Collections.emptyList();
        searchRevision++;predictionRevision++;recentEvent=null;
        // No suggestion from the previous editor may flash on a fresh field.
        lastCandidateRevision=-1;
        for(int i=0;i<suggestions.length;i++) {
            visibleWords[i]="";wordActions[i]=null;
            if(suggestions[i]!=null){suggestions[i].setText("");suggestions[i].setEnabled(false);}
        }
        if(root!=null){
            renderToolbar();renderKeyboard();
            if(!typingSensitive() && !privateMode) {
                updateSuggestionButtons(Collections.emptyList(),"","",false,predictionRevision);
                if(typingKind()==EditorPolicy.Kind.URI || typingKind()==EditorPolicy.Kind.EMAIL)
                    showEditorShortcuts(predictionRevision);
                else {
                    restoreSecondRowClicks();
                        }
            }
            refreshSuggestions();
        }
    }
    @Override public void onStartInputView(EditorInfo attribute, boolean restarting) {
        super.onStartInputView(attribute,restarting);
        info=attribute;sensitive=isPrivateField(attribute);
        editorKind=EditorPolicy.classify(attribute==null?0:attribute.inputType,
            attribute==null?0:attribute.imeOptions);
        // EditorInfo and the snapshot determine automatic Shift. Do not erase
        // explicit one-time Shift while the keyboard view is reopened.
        InputConnection ic=getCurrentInputConnection();
        if(Build.VERSION.SDK_INT>=31 && ic!=null)ic.setImeConsumesInput(gifField!=null);
        refreshSettings();captureClipboard();refreshSuggestions();
    }
    @Override public void onFinishInput() {
        localModelEpoch++;promptSession.clear();
        predictions.clearPersonalContext();
        if(!neuralWorker.isShutdown())neuralWorker.execute(localEngine::clear);
        symbolRun.clear();
        finishTypedDraft();
        super.onFinishInput();
    }
    @Override public void onFinishInputView(boolean finishingInput) {
        symbolRun.clear();
        finishTypedDraft();
        cancelSpaceGesture();
        closeGifField();
        clipboardRevision++;
        super.onFinishInputView(finishingInput);
    }

    /** A gesture from a previous field must never move a new field's cursor. */
    private void cancelSpaceGesture() {
        if(spaceHold!=null)handler.removeCallbacks(spaceHold);
        spaceHold=null;spaceSwipe=null;spaceCursor=null;
        spacePointerId=MotionEvent.INVALID_POINTER_ID;
        spaceDragged=false;
        if(activeSpaceKey!=null)activeSpaceKey.setText("Leerzeichen");
        activeSpaceKey=null;
    }
    @Override public void onUpdateSelection(int oldStart,int oldEnd,int newStart,int newEnd,int candidatesStart,int candidatesEnd) {
        super.onUpdateSelection(oldStart,oldEnd,newStart,newEnd,candidatesStart,candidatesEnd);
        if(learnsMessageText() && draft.hasInput() && oldEnd>0 && newStart==0 && newEnd==0) {
            InputConnection ic=getCurrentInputConnection();
            if(ic!=null) {
                CharSequence left=ic.getTextBeforeCursor(1,0),right=ic.getTextAfterCursor(1,0);
                if(left!=null && left.length()==0 && right!=null && right.length()==0)
                    editorCleared();
            }
        }
        if(root!=null && KeyboardLayoutPolicy.predictsIn(mode)) {
            uiSelectionUpdates++;
            if(spaceSwipe!=null && spaceSwipe.active())return;
            // A held spacebar can produce many selection notifications.
            // Repaint only after the drag ends, never for each cursor step.
            refreshSuggestions();
        }
    }
    private boolean isPrivateField(EditorInfo e) {
        if(e==null)return true;
        int type=e.inputType;
        int cls=type & InputType.TYPE_MASK_CLASS;
        int var=type & InputType.TYPE_MASK_VARIATION;
        if((e.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)!=0)return true;
        if(cls!=InputType.TYPE_CLASS_TEXT)return true;
        if((type & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)!=0)return true;
        return var==InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            var==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            var==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            var==InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            var==InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            var==InputType.TYPE_TEXT_VARIATION_URI ||
            var==InputType.TYPE_TEXT_VARIATION_FILTER;
    }
    private TextView button(String text,int sp,int fill,int h) {
        TextView v=new TextView(this);v.setText(text);v.setTextSize(sp);v.setTextColor(TEXT);
        v.setGravity(Gravity.CENTER);v.setBackground(background(fill));
        v.setMinHeight(dp(h));v.setContentDescription(text);
        return v;
    }
    private InputConnection typingConnection() {
        return gifField!=null?gifConnection:getCurrentInputConnection();
    }
    private EditorPolicy.Kind typingKind() {
        return gifField!=null?EditorPolicy.Kind.PROSE:editorKind;
    }
    private boolean typingSensitive() {return gifField==null && sensitive;}
    private void clearSavedDraft() {
        savedDraftEvent=null;savedDraftContext=null;
    }
    private PredictionModel.Event saveTyped(TextContext word) {
        PredictionModel.Event event=predictions.learnTyped(word.prefix,word.previous,word.beforePrevious);
        database.persist(event,word.prefix,1);
        catchupTyped(event,word.prefix);
        return event;
    }
    private void finishTypedDraft() {
        TextContext word=draft.finish();
        if(word!=null && learnsMessageText()) {
            savedDraftEvent=saveTyped(word);
            savedDraftContext=word;
        }
    }
    private void editorCleared() {
        localModelEpoch++;promptSession.clear();
        selectionSpacing.clear();spacingPendingSymbol="";
        finishTypedDraft();draft.reset();clearSavedDraft();
    }
    private void reopenSavedDraft(InputConnection ic) {
        if(savedDraftEvent==null)return;
        // Only when returning to an already counted draft, verify the caret
        // before retracting its old spelling. Normal key taps do no editor read.
        CharSequence left=ic.getTextBeforeCursor(350,0);
        if(TypedWordDraft.same(savedDraftContext,TextContext.fromBeforeCursor(left))) {
            predictions.undo(savedDraftEvent);
            catchupUndo(savedDraftEvent);
            database.persist(savedDraftEvent,savedDraftContext.prefix,-1);
            draft.resume(left.toString(),savedDraftContext);
        }
        clearSavedDraft();
    }
    private boolean learnsMessageText() {
        return gifField==null && !sensitive && !privateMode && EditorPolicy.learns(editorKind);
    }

    private void updatePredictionRowVisibility() {
        boolean enabled=KeyboardLayoutPolicy.predictsIn(mode) && !typingSensitive() && !privateMode;
        if(suggestionRow!=null)suggestionRow.setVisibility(enabled?View.VISIBLE:View.GONE);
        boolean address=KeyboardLayoutPolicy.predictsIn(mode) && !privateMode &&
            (typingKind()==EditorPolicy.Kind.URI || typingKind()==EditorPolicy.Kind.EMAIL);
        if(detailFrame!=null)detailFrame.setVisibility(enabled||address?View.VISIBLE:View.GONE);
    }
    private void renderToolbar() {
        if(toolbar==null)return;
        toolbar.removeAllViews();
        if("clipboard".equals(mode)) {
            TextView back=button("‹",22,KEY,33);
            back.setContentDescription("Zurück zur Tastatur");
            back.setOnClickListener(v->showMode("letters"));
            toolbar.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            toolbar.addView(back,new LinearLayout.LayoutParams(dp(44),dp(33)));
            return;
        }
        toolbar.setGravity(Gravity.CENTER);
        toolbarAction("📋","Zwischenablage",() -> showMode("clipboard"));
        toolbarAction("☻","Emoji",() -> showMode("emoji"));
        toolbarAction("GIF","GIF-Suche",() -> showMode("gif"));
        toolbarAction("←","Cursor nach links",() -> arrow(KeyEvent.KEYCODE_DPAD_LEFT));
        toolbarAction("→","Cursor nach rechts",() -> arrow(KeyEvent.KEYCODE_DPAD_RIGHT));
        toolbarAction(privateMode?"🔒":"◉","Privatmodus",() -> {
            draft.reset();clearSavedDraft();
            privateMode=!privateMode;
            localModelEpoch++;promptSession.clear();predictions.clearPersonalContext();
            neuralWorker.execute(localEngine::clear);
            getSharedPreferences("keyboard_settings",0).edit().putBoolean("incognito",privateMode).apply();
            renderToolbar();updatePredictionRowVisibility();refreshSuggestions();
            toast(privateMode?"Privatmodus an":"Privatmodus aus");
        });
        toolbarAction("⚙","Einstellungen",() -> {
            Intent i=new Intent(this,SettingsActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        });
    }
    private void toolbarAction(String label,String hint,Runnable handler) {
        TextView t=button(label,16,0xff24313c,33);t.setContentDescription(hint);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(33),1);p.setMargins(dp(2),0,dp(2),0);
        toolbar.addView(t,p);t.setOnClickListener(v->handler.run());
    }
    private void showMode(String requested) {
        if("gif".equals(requested)) {
            if(gifField==null){
                localModelEpoch++;promptSession.clear();
                finishTypedDraft();
            }
            recentEvent=null;
            if(gifField==null) {
                layoutBeforeGif=mode.equals("numbers") || mode.equals("symbols")?mode:"letters";
                if(!mode.equals("letters") && !mode.equals("symbols")) {
                    mode="letters";renderToolbar();renderKeyboard();
                }
                showGifPanel();
            } else {
                closeGifField();
                mode=layoutBeforeGif;
                renderToolbar();renderKeyboard();
            }
        } else {
            mode=requested.equals(mode)?"letters":requested;
            renderToolbar();renderKeyboard();
        }
        refreshSuggestions();
    }
    @Override public boolean onKeyDown(int code,KeyEvent event) {
        if(gifField!=null && isInputViewShown() && !event.isSystem() &&
            ("letters".equals(mode) || "symbols".equals(mode))) {
            if(code==KeyEvent.KEYCODE_ENTER || code==KeyEvent.KEYCODE_NUMPAD_ENTER) {
                if(event.getRepeatCount()==0)searchGif();
            } else if(!event.isCtrlPressed() || !gifField.onKeyShortcut(code,event)) {
                gifField.onKeyDown(code,event);
            }
            return true;
        }
        return super.onKeyDown(code,event);
    }
    @Override public boolean onKeyUp(int code,KeyEvent event) {
        if(gifField!=null && isInputViewShown() && !event.isSystem() &&
            ("letters".equals(mode) || "symbols".equals(mode))) {
            if(code!=KeyEvent.KEYCODE_ENTER && code!=KeyEvent.KEYCODE_NUMPAD_ENTER)
                gifField.onKeyUp(code,event);
            return true;
        }
        return super.onKeyUp(code,event);
    }

    private void closeGifField() {
        if(gifField!=null){localModelEpoch++;promptSession.clear();}
        searchRevision++;
        gifField=null;
        if(gifConnection!=null)gifConnection.closeConnection();
        gifConnection=null;gifResults=null;
        if(Build.VERSION.SDK_INT>=31 && gifHost!=null)gifHost.setImeConsumesInput(false);
        gifHost=null;
        if(gifPane!=null){gifPane.removeAllViews();gifPane.setVisibility(View.GONE);}
    }

    private static final class EditorSnapshot {
        final String before,after;
        final boolean selection;
        boolean hasSurroundingText=true;
        EditorSnapshot(String before,String after,boolean selection) {
            this.before=before;this.after=after;this.selection=selection;
        }
    }

    /** Single editor transaction instead of three to seven IPC calls. */
    private EditorSnapshot captureEditor(InputConnection ic) {
        if(Build.VERSION.SDK_INT>=31) {
            SurroundingText s=ic.getSurroundingText(4096,24,0);
            if(s!=null && s.getText()!=null) {
                String content=s.getText().toString();
                int start=Math.max(0,Math.min(content.length(),s.getSelectionStart()));
                int end=Math.max(0,Math.min(content.length(),s.getSelectionEnd()));
                return new EditorSnapshot(content.substring(0,Math.min(start,end)),
                    content.substring(Math.max(start,end)),start!=end);
            }
        }
        // Compatibility with old or custom InputConnections.
        CharSequence b=ic.getTextBeforeCursor(4096,0);
        CharSequence a=ic.getTextAfterCursor(24,0);
        CharSequence selected=ic.getSelectedText(0);
        EditorSnapshot snapshot=new EditorSnapshot(b==null?"":b.toString(),a==null?"":a.toString(),
            selected!=null && selected.length()>0);
        snapshot.hasSurroundingText=b!=null && a!=null;
        return snapshot;
    }

    /** Debounced scheduling only: never rank words or query editor on keypress. */
    private String personalPreviousToken(String before) {
        List<GrammarTokens.Token> pieces=GrammarTokens.tokenize(before);
        if(pieces.isEmpty())return TokenHistory.START;
        String active=GrammarTokens.activeWord(before);
        int index=active.isEmpty()?pieces.size()-1:pieces.size()-2;
        return index<0?TokenHistory.START:pieces.get(index).text;
    }
    private void persistTokenChange(TokenHistory.Event event,int delta) {
        if(event==null)return;
        database.persistToken(event,delta);
        if(!tokenHistoryReady)tokenCatchup.add(new TokenChange(event,delta));
    }
    private void rememberToken(String preceding,String next) {
        persistTokenChange(tokenHistory.learn(preceding,next),1);
    }
    private void showEditorShortcuts(int revision) {
        if(secondSuggestionRow==null || revision!=predictionRevision)return;
        final EditorPolicy.Kind kind=typingKind();
        String[] choices=EditorPolicy.shortcuts(kind);
        for(int i=0;i<3;i++) {
            final int idx=i;
            String value=i<choices.length?choices[i]:"";
            TextView button=suggestions[3+i];
            if(button==null)continue;
            button.setText(value);button.setEnabled(!value.isEmpty());
            button.setContentDescription("URL/E-Mail Zeichen: "+value);
            button.setOnClickListener(v -> {
                if(typingKind()!=kind || !KeyboardLayoutPolicy.predictsIn(mode) ||
                    privateMode || idx>=choices.length)return;
                InputConnection ic=typingConnection();
                if(ic!=null){selectionSpacing.clear();ic.commitText(value,1);refreshSuggestions();}
            });
        }
        secondSuggestionRow.setVisibility(View.VISIBLE);
    }
    private void restoreSecondRowClicks() {
        for(int i=3;i<suggestions.length;i++)if(suggestions[i]!=null) {
            final int idx=i;
            suggestions[i].setOnClickListener(v -> clickWordSlot(idx));
        }
    }
    private void refreshSuggestions() {
        final int revision=++predictionRevision;
        final long requestedAt=android.os.SystemClock.elapsedRealtimeNanos();
        if(scheduledSnapshot!=null)handler.removeCallbacks(scheduledSnapshot);
        if(scheduledNeural!=null)handler.removeCallbacks(scheduledNeural);
        if(scheduledPendingControls!=null)handler.removeCallbacks(scheduledPendingControls);
        scheduledSnapshot=() -> calculateSuggestions(revision,requestedAt);
        handler.postDelayed(scheduledSnapshot,REFRESH_DELAY_MS);
        // Slow editors and neural inference can take seconds. Never leave
        // clickable suggestions that belong to the previous cursor context.
        // Show genuine controls after a short grace period instead of flicker
        // on every fast keystroke. No editor text or model IPC is required.
        scheduledPendingControls=() -> {
            if(revision!=predictionRevision || !KeyboardLayoutPolicy.predictsIn(mode) ||
                typingSensitive() || privateMode ||
                typingKind()==EditorPolicy.Kind.URI || typingKind()==EditorPolicy.Kind.EMAIL)return;
            if(lastCandidateRevision!=revision)showPendingWordControls(revision);
        };
        handler.postDelayed(scheduledPendingControls,105);
    }
    private void showPendingWordControls(int revision) {
        if(revision!=predictionRevision)return;
        lastCandidateRevision=revision;
        lastRankedSuggestionWords=Collections.emptyList();
        lastSuggestionPrefix="";lastSuggestionBefore="";
        String[] actions={"left","clipboard","right","emoji","gif","clipboard"};
        String[] names={"←","📋","→","☻","GIF","📋"};
        for(int i=0;i<suggestions.length;i++) {
            visibleWords[i]="";
            wordActions[i]=actions[i];
            TextView button=suggestions[i];
            if(button==null)continue;
            button.setText(names[i]);
            button.setContentDescription("Funktion: "+actions[i]);
            button.setEnabled(true);
        }
    }

    /** No blocking editor IPC is allowed on the keyboard input/UI thread. */
    private void calculateSuggestions(int revision,long requestedAt) {
        if(revision!=predictionRevision || active!=this || suggestions[0]==null)return;
        if(typingKind()==EditorPolicy.Kind.URI || typingKind()==EditorPolicy.Kind.EMAIL) {
            updateSuggestionButtons(Collections.emptyList(),"","",false,revision);
            showEditorShortcuts(revision);
            return;
        }
        if(typingSensitive() || privateMode || !EditorPolicy.predictsWords(typingKind()) ||
            !KeyboardLayoutPolicy.predictsIn(mode)) {
            updateSuggestionButtons(Collections.emptyList(),"","",false,revision);
            return;
        }
        // Capture the connection reference on the UI thread, then read its
        // surrounding text on a dedicated worker. Remote editors can stall a
        // read for hundreds of milliseconds; never make typing wait for it.
        final InputConnection ic=typingConnection();
        if(ic==null)return;
        // A local EditText belongs to the UI thread. Workers consume an immutable
        // snapshot, just as they do after reading a remote app editor.
        final EditorSnapshot local=gifField==null?null:captureEditor(ic);
        final long snapshotEpoch=localModelEpoch;
        final NeuralPredictionMode predictionMode=neuralMode;
        fastPredictWorker.execute(() -> {
            if(revision!=predictionRevision)return;
            long started=android.os.SystemClock.elapsedRealtimeNanos();
            EditorSnapshot snapshot;
            try {snapshot=local!=null?local:captureEditor(ic);}
            catch(Exception ex) {
                android.util.Log.w("KontextTastatur","Editor snapshot unavailable",ex);
                return;
            }
            long took=android.os.SystemClock.elapsedRealtimeNanos()-started;
            if(revision!=predictionRevision)return;
            String actualBefore=snapshot.before;
            String before=selectionSpacing.predictionText(actualBefore);
            boolean insideWord=!actualBefore.isEmpty()&&!snapshot.after.isEmpty() &&
                Character.isLetter(actualBefore.charAt(actualBefore.length()-1)) &&
                Character.isLetter(snapshot.after.charAt(0));
            TextContext context=TextContext.fromBeforeCursor(before);
            // A sentence opening has no previous word. Only real observed
            // first words and their confirmed continuations may be shown.
            String language=LanguageContext.detect(before,predictions);
            TokenHistory.Context tokenContext=TokenHistory.context(before);
            String tokenPrefix=tokenContext.prefix;
            String tokenPrev=tokenContext.previous;
            boolean symbolPrefix=TokenHistory.isSymbol(tokenPrefix);
            List<String> tokens=tokenHistory.predict(tokenPrev,tokenPrefix,6);
            // The primary word ranker has more context for an ordinary predecessor.
            if(!context.previous.isEmpty() &&
                TextContext.normalize(tokenPrev).equals(TextContext.normalize(context.previous))) {
                // The word ranker handles word transitions; token history still
                // owns explicitly learned punctuation and symbol transitions.
                List<String> symbols=new ArrayList<>();
                for(String item:tokens)if(TokenHistory.isSymbol(item))symbols.add(item);
                tokens=symbols;
            }
            // Retrieve observed marks independently of the most frequent
            // word transitions, so they cannot vanish behind six words.
            final List<String> learnedMarks=tokenHistory.predictSymbols(tokenPrev,tokenPrefix,6);
            if(symbolPrefix) {
                // Exact existing run is a no-op, not a selectable suggestion.
                // Keep longer learned runs and words following the mark.
                List<String> following=new ArrayList<>();
                for(String item:tokenHistory.predict(tokenPrefix,"",6))
                    if(!TokenHistory.isSymbol(item))following.add(item);
                tokens=SuggestionMixer.merge(learnedMarks,following,6,"");
            }else if(context.prefix.isEmpty()){
                tokens=SuggestionMixer.merge(learnedMarks,tokens,6,"");
            }
            final String filterPrefix=symbolPrefix?"":tokenPrefix;
            final List<String> tokenChoices=tokens;
            List<String> personalWords=symbolPrefix?Collections.emptyList():
                predictions.predictPersonal(context.prefix,context.previous,
                    context.beforePrevious,language,6);
            // Use all observed sentence words. A verb several words earlier
            // can disambiguate the next noun where the last bigram cannot.
            PhraseTable contextPhrases="en".equals(language)?englishPhrases:germanPhrases;
            SentenceAssociations semantics="en".equals(language)?englishSemantics:null;
            List<String> phraseFirst=contextPhrases==null?Collections.emptyList():
                contextPhrases.nextWordCandidates(before,24);
            final Map<String,Double> semanticScores=semantics==null?Collections.emptyMap():
                semantics.scoreCandidates(before,phraseFirst,true);
            // Confirmed personal observations outrank token-history and model evidence.
            List<String> quickFirst=SuggestionMixer.personalAndSymbols(personalWords,
                tokenChoices,6,filterPrefix);
            List<String> ranked=(snapshot.selection||insideWord)?Collections.emptyList():
                SuggestionMixer.merge(quickFirst,
                    predictions.predict(context.prefix,context.previous,
                        context.beforePrevious,semanticScores,language,6),6,filterPrefix);
            // Publish only the upper statistical row immediately. The lower
            // row cannot contain a statistical prediction, even while waiting.
            final List<String> statistical=SuggestionSlots.upper(ranked);
            final long rankedAt=android.os.SystemClock.elapsedRealtimeNanos();
            handler.post(() -> {
                if(active!=this || revision!=predictionRevision)return;
                uiSnapshotCount++;uiSnapshotTotalNs+=took;
                uiSnapshotMaxNs=Math.max(uiSnapshotMaxNs,took);
                if(learnsMessageText() && snapshot.hasSurroundingText) {
                    if(snapshot.before.isEmpty() && snapshot.after.isEmpty() && draft.hasInput())
                        editorCleared();
                    else draft.observe(snapshot.before,snapshot.after,snapshot.selection);
                }
                updateAutoShiftFromText(actualBefore);
                restoreSecondRowClicks();
                updateSuggestionButtons(SuggestionSlots.compose(statistical,Collections.emptyList()),
                    context.prefix,before,false,revision);
            });
            if(snapshot.selection || insideWord || revision!=predictionRevision)return;
            // Even six confirmed statistical choices cannot suppress the
            // independent LLM row. Preserve punctuation-run behavior.
            if(!neuralEnabled()||(symbolPrefix&&!predictionMode.symbols()))return;
            final java.io.File localModelFile=localModelStore==null?null:localModelStore.file();
            final long epoch=snapshotEpoch;
            if(localModelFile==null||epoch!=localModelEpoch)return;
            final PredictionModel promptModel=predictions;
            List<GemmaPrompt.Evidence> history=promptModel.gemmaEvidence(
                context.prefix,context.previous,context.beforePrevious,language);
            List<String> spellings=new ArrayList<>();
            if(!context.prefix.isEmpty())
                spellings.addAll(promptModel.gemmaSpellingCandidates(context.prefix,
                    context.previous,context.beforePrevious,language,4));
            spellings.addAll(ranked);
            // The default restores the compact 0.40 conditioning and its
            // original model-score ranking. The later global phrase examples,
            // authored bonuses and broader vocabulary ranking are opt-in only.
            final boolean extended=predictionMode.extended();
            final GemmaPrompt.Request baseRequest=extended?
                GemmaPrompt.naturalPersonalRequest(promptModel,before,context,history,spellings):
                GemmaPrompt.contextStableRequest(promptModel,before,context,history,spellings);
            final Map<String,Double> authored=extended&&context.prefix.isEmpty()?
                promptModel.authoredPrior(context.prefix,context.previous,context.beforePrevious):
                Collections.emptyMap();
            final String profileLanguage=LanguageContext.detect(before,promptModel);
            final PredictionModel.BroaderHistory broader=extended?promptModel.broaderHistory(
                baseRequest.completed,baseRequest.fragment,profileLanguage):
                new PredictionModel.BroaderHistory(Collections.emptyMap(),Collections.emptyMap(),Collections.emptyList());
            final GemmaPrompt.Request freshRequest=extended?
                GemmaPrompt.styleExamplesRequest(promptModel,baseRequest,profileLanguage):baseRequest;
            final boolean useAuthored=extended&&(!authored.isEmpty()||!broader.vocabulary.isEmpty());
            final long preparedAt=android.os.SystemClock.elapsedRealtimeNanos();
            handler.post(() -> {
                if(revision!=predictionRevision)return;
                scheduledNeural=() -> {
                    if(revision!=predictionRevision)return;
                    neuralWorker.execute(() -> {
                        if(revision!=predictionRevision||!neuralEnabled()||epoch!=localModelEpoch)return;
                        long start=android.os.SystemClock.elapsedRealtimeNanos();
                        GemmaPrompt.Request stable=extended?promptSession.stabilize(
                            promptModel,epoch,freshRequest,GemmaPrompt.PERSONAL_CONTEXT_WINDOW,
                            ()->revision==predictionRevision&&epoch==localModelEpoch):freshRequest;
                        final GemmaPrompt.Request stableRequest=predictionMode.symbols()?
                            stable.withSymbols(symbolPrefix?tokenPrefix:"",learnedMarks):stable;
                        final GemmaPrompt.Request localModelRequest=useAuthored?
                            GemmaPrompt.broaderCandidates(promptModel,stableRequest,authored,broader,statistical):stableRequest;
                        java.util.function.BooleanSupplier current=()->revision==predictionRevision&&epoch==localModelEpoch;
                        // Score every displayed neural word with LFM. A small
                        // number of observed authored candidates replace
                        // generic fixed paths within the same decode budget.
                        List<GemmaPrompt.ScoredWord> generated=useAuthored?
                            localEngine.predictAuthored(localModelFile,localModelRequest,6,epoch,statistical,current):
                            localEngine.predict(localModelFile,localModelRequest,6,epoch,statistical,current);
                        if(!current.getAsBoolean())return;
                        List<String> lower=extended?GemmaPrompt.rankGenerated(statistical,generated,
                            localModelRequest,SuggestionSlots.ROW_COUNT,GemmaPrompt.REPETITION_STRENGTH,
                            authored,GemmaPrompt.AUTHORED_STRENGTH,broader.vocabulary,broader.topics,
                            GemmaPrompt.BROAD_PERSONAL_STRENGTH):GemmaPrompt.rankGenerated(
                                statistical,generated,localModelRequest,SuggestionSlots.ROW_COUNT);
                        final long inferenceEnd=android.os.SystemClock.elapsedRealtimeNanos();
                        final long[] metrics=localEngine.metrics();
                        android.util.Log.i("KeyboardLocalModel","Prediction candidates="+generated.size()+
                            " lower="+lower.size()+" total_ms="+((inferenceEnd-start)/1000000)+
                            " context_ms="+(metrics[0]/1000000)+" token_ms="+(metrics[2]/1000000)+
                            " selection_ms="+((metrics[1]+metrics[3])/1000000)+
                            " reused_paths="+metrics[9]+" pruned_paths="+metrics[10]);
                        handler.post(()->{
                            if(active==this&&revision==predictionRevision&&epoch==localModelEpoch&&
                                !typingSensitive()&&!privateMode&&neuralEnabled()&&
                                KeyboardLayoutPolicy.predictsIn(mode)){
                                updateLlmRow(lower,revision);
                                if(!lower.isEmpty()&&metrics[4]>0&&lastCandidateRevision==revision){
                                    PredictionTimings.record(new PredictionTimings.Sample(
                                        requestedAt,started,took,rankedAt,preparedAt,start,
                                        inferenceEnd,android.os.SystemClock.elapsedRealtimeNanos(),metrics));
                                }
                            }
                        });
                    });
                };
                // The editor debounce already coalesces rapid typing. Do not
                // add another artificial delay after the request is prepared.
                handler.post(scheduledNeural);
            });
        });
    }

    /** The middle slot remains highest ranked; apply case only at display time. */
    private void updateSuggestionButtons(List<String> ranked,String prefix,String before,
                                         boolean capital,int revision) {
        lastCandidateRevision=revision;
        if(suggestions[0]==null)return;
        lastRankedSuggestionWords=new ArrayList<>(ranked);
        lastSuggestionPrefix=prefix;lastSuggestionBefore=before;
        renderSuggestionPositions(0,SuggestionSlots.COUNT,capital);
    }

    /** The asynchronous LLM completion must never re-render the upper row.
     * Its words, buttons, actions and capitalization remain exactly as shown. */
    private void updateLlmRow(List<String> lower,int revision) {
        if(revision!=predictionRevision||lastCandidateRevision!=revision||
            lastRankedSuggestionWords.size()!=SuggestionSlots.COUNT||suggestions[3]==null)return;
        List<String> upper=new ArrayList<>(lastRankedSuggestionWords.subList(0,SuggestionSlots.ROW_COUNT));
        lastRankedSuggestionWords=SuggestionSlots.compose(upper,lower);
        renderSuggestionPositions(SuggestionSlots.ROW_COUNT,SuggestionSlots.COUNT,false);
    }

    private void renderSuggestionPositions(int first,int end,boolean capital) {
        List<String> ranked=lastRankedSuggestionWords;
        String prefix=lastSuggestionPrefix,before=lastSuggestionBefore;
        String language=LanguageContext.detect(before,predictions);
        GermanCaseModel casing=germanCaseModel;
        for(int position=first;position<end;position++) {
            int rankedPosition=SuggestionSlots.rankForPosition(position);
            if(rankedPosition>=ranked.size()||ranked.get(rankedPosition).isEmpty()) {
                visibleWords[position]="";continue;
            }
            String rawCandidate=ranked.get(rankedPosition);
            if(TokenHistory.isSymbol(rawCandidate)){
                // Symbols are literal Unicode sequences, never case-matched
                // against a word prefix or transformed by Shift.
                visibleWords[position]=rawCandidate;continue;
            }
            String candidate=CommonLexiconCase.canonical(rawCandidate,language);
            // Personal frequency decides WHICH word, not HOW the word is
            // capitalized in the current sentence. The user's manually typed
            // prefix still wins; otherwise use language and sentence context.
            // German noun/verb spelling uses the contextual casing corpus.
            // Unknown proper nouns retain their observed capitalization.
            String natural="de".equals(language)&&casing!=null?
                casing.apply(candidate,prefix,before,false):
                WordCase.display(candidate,prefix,before,capital);
            // Manually tapping Shift overrides the displayed initial, even
            // if a lowercase prefix had already been typed. Caps Lock applies
            // to the entire suggestion. Never change the stored word counts.
            visibleWords[position]=shiftController.applyWord(natural,prefix);
        }
        for(int i=first;i<end;i++) {
            String value=visibleWords[i];
            if(!value.isEmpty()) {
                wordActions[i]=null;
                suggestions[i].setText(value);
                suggestions[i].setContentDescription("Wortvorschlag: "+value+
                    (i<SuggestionSlots.ROW_COUNT?" (Statistik)":" (LLM)"));
                suggestions[i].setEnabled(true);
            } else if(!typingSensitive() && !privateMode && KeyboardLayoutPolicy.predictsIn(mode)) {
                String[] actions={"left","clipboard","right","emoji","gif","clipboard"};
                String[] names={"←","📋","→","☻","GIF","📋"};
                wordActions[i]=actions[i];
                suggestions[i].setText(names[i]);
                suggestions[i].setContentDescription("Funktion: "+actions[i]);
                suggestions[i].setEnabled(true);
            } else {
                wordActions[i]=null;
                suggestions[i].setText(i==1?(sensitive?"Privates Feld":
                    privateMode?"Privatmodus":""):"");
                suggestions[i].setContentDescription(suggestions[i].getText());
                suggestions[i].setEnabled(false);
            }
        }
    }
    /** Empty prediction slots remain useful controls, not empty or fake text. */
    private void clickWordSlot(int position) {
        if(position<0 || position>=wordActions.length)return;
        String action=wordActions[position];
        if("left".equals(action)) {arrow(KeyEvent.KEYCODE_DPAD_LEFT);return;}
        if("right".equals(action)) {arrow(KeyEvent.KEYCODE_DPAD_RIGHT);return;}
        if("clipboard".equals(action)||"emoji".equals(action)||"gif".equals(action)) {
            showMode(action);return;
        }
        chooseSuggestion(position);
    }
    private void chooseSuggestion(int position) {
        String chosen=visibleWords[position];
        if(chosen==null || chosen.isEmpty() || privateMode || typingSensitive() ||
            lastCandidateRevision!=predictionRevision)return;
        InputConnection ic=typingConnection();if(ic==null)return;
        CharSequence beforeChars=ic.getTextBeforeCursor(500,0);
        if(beforeChars==null)return;
        String actualBefore=beforeChars.toString();
        CharSequence selected=ic.getSelectedText(0);
        if(selected!=null && selected.length()>0)return;
        if(TokenHistory.isSymbol(chosen)) {
            String prefix=GrammarTokens.activeSymbol(actualBefore);
            if(!prefix.isEmpty()) {
                if(chosen.equals(prefix))return;
                if(!chosen.startsWith(prefix)) {enterDelimiter(chosen);return;}
                ic.beginBatchEdit();
                boolean inserted;
                try {
                    inserted=ic.deleteSurroundingText(prefix.length(),0) &&
                        ic.commitText(chosen,1);
                } finally {ic.endBatchEdit();}
                if(!inserted)return;
                if(learnsMessageText())
                    symbolRun.replace(actualBefore,chosen,tokenHistory,this::persistTokenChange);
                selectionSpacing.committedSymbol(actualBefore,chosen,prefix.length());
                spacingPendingSymbol=chosen;
                refreshSuggestions();
            } else enterDelimiter(chosen);
            return;
        }
        if(!PersonalNextWords.valid(chosen))return;
        String predictionBefore=selectionSpacing.predictionText(actualBefore);
        TextContext context=TextContext.fromBeforeCursor(predictionBefore);
        SuggestionSpacing.WordInsertion plan=selectionSpacing.word(actualBefore,context.prefix,chosen);
        boolean hasPreviousSuggestion=selectionSpacing.pendingWord(actualBefore);
        String previousSymbol=GrammarTokens.activeSymbol(actualBefore);
        // Preserve learned behavior separately from the model's word counts.
        if(learnsMessageText()) {
            if(!previousSymbol.isEmpty())
                database.recordSpacing("selected_after_symbol",previousSymbol,plan.addedSpace);
            if(hasPreviousSuggestion)
                database.recordSpacing("between_suggestions","word",plan.addedSpace);
            reopenSavedDraft(ic);draft.reset();
        }
        symbolRun.clear();
        ic.beginBatchEdit();
        boolean inserted;
        try {
            inserted=(plan.removePrefix==0 ||
                ic.deleteSurroundingText(plan.removePrefix,0)) && ic.commitText(plan.text,1);
        } finally {ic.endBatchEdit();}
        if(!inserted)return;
        selectionSpacing.committedWord(actualBefore,plan);
        spacingPendingSymbol="";
        recentEvent=null;
        if(learnsMessageText()) {
            PredictionModel.Event event=predictions.learnSelection(
                context.prefix,chosen,context.previous,context.beforePrevious);
            database.persist(event,chosen,1);
            catchupChoice(event,chosen);
            TokenHistory.Context tokens=TokenHistory.context(predictionBefore);
            // A selected word after punctuation is learned as a continuation
            // of that mark, not of the earlier lexical word.
            rememberToken(TokenHistory.isSymbol(tokens.prefix)?tokens.prefix:tokens.previous,chosen);
            recentEvent=event;recentSurface=chosen;recentAt=System.currentTimeMillis();
        }
        shiftController.consumeSuggestion();
        synchronizeShift();
        updateAutoShiftFromText(actualBefore.substring(0,
            actualBefore.length()-plan.removePrefix)+plan.text);
        refreshSuggestions();
    }
    private void renderKeyboard() {
        if(keys==null || panel==null)return;
        updatePredictionRowVisibility();
        cancelSpaceGesture();
        keys.removeAllViews();letterViews.clear();letterNames.clear();
        shiftKeyView=null;
        panel.removeAllViews();panel.setVisibility(View.GONE);
        boolean textLayout=mode.equals("letters") || mode.equals("symbols");
        gifPane.setVisibility(gifField!=null && textLayout?View.VISIBLE:View.GONE);
        keys.setVisibility(View.VISIBLE);
        if(mode.equals("emoji")){showEmojiPanel();return;}
        if(mode.equals("clipboard")){showClipboardPanel();return;}
        if(mode.equals("numbers")) {
            row(new String[]{"1","2","3"},null);
            row(new String[]{"4","5","6"},null);
            row(new String[]{"7","8","9"},null);
            row(new String[]{"-","0","⌫"},null);
            row(new String[]{"ABC",",",".","↵"},new float[]{1.5f,1,1,1.5f});
            return;
        }
        if(mode.equals("symbols")) {
            row(new String[]{"1","2","3","4","5","6","7","8","9","0"},null);
            row(new String[]{"@","#","€","%","&","-","+","(",")","/"},null);
            row(new String[]{"=","*","\"","'",":",";","!","?","_","⌫"},null);
        } else {
            // Numeric shortcuts are permanently available without switching modes.
            row(new String[]{"1","2","3","4","5","6","7","8","9","0"},null);
            row(new String[]{"q","w","e","r","t","z","u","i","o","p","ü"},null);
            row(new String[]{"a","s","d","f","g","h","j","k","l","ö","ä"},null);
            row(new String[]{"⇧","y","x","c","v","b","n","m","ß","⌫"},
                new float[]{1.35f,1,1,1,1,1,1,1,1,1.35f});
        }
        row(new String[]{mode.equals("symbols")?"ABC":"?123",",","☻","Leerzeichen",".","↵"},
            new float[]{1.45f,0.8f,0.8f,4.2f,0.8f,1.35f});
        updateShiftLabels();
    }
    private void row(String[] captions,float[] widths) {
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,dp(49));
        rp.bottomMargin=dp(3);keys.addView(row,rp);
        for(int i=0;i<captions.length;i++) {
            final String original=captions[i];
            boolean character=original.length()==1 && Character.isLetter(original.charAt(0));
            String output=character && (shift||caps) ? (original.equals("ß")?"ẞ":original.toUpperCase(Locale.GERMAN)):original;
            TextView v=button(output,original.equals("Leerzeichen")?13:20,
                original.equals("⌫")||original.equals("⇧")||original.equals("↵")?PRESSED:KEY,45);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(45),widths==null?1:widths[i]);
            p.setMargins(dp(2),dp(1),dp(2),dp(1));row.addView(v,p);
            if(character) {letterViews.add(v);letterNames.add(original);}
            if("⇧".equals(original))shiftKeyView=v;
            if("↵".equals(original) && gifField!=null)v.setContentDescription("GIF-Suche starten");
            v.setOnClickListener(w -> press(original));
            if("Leerzeichen".equals(original)) {
                v.setContentDescription("Leerzeichen. Halten und links oder rechts schieben, um den Cursor zu bewegen.");
                v.setOnTouchListener(this::spaceTouch);
            }
            String favorite=KeyPriority.favorite(original,false);
            if(favorite!=null) {
                // Release after an extended hold inserts the preferred umlaut.
                // Drag UP while holding to access the less frequently used popup.
                v.setContentDescription(output+"; lange halten für "+favorite+
                    "; nach oben ziehen für weitere Sonderzeichen");
                v.setOnTouchListener(new View.OnTouchListener() {
                    long start;
                    float downX,downY;
                    boolean submenu;
                    @Override public boolean onTouch(View target,MotionEvent event) {
                        switch(event.getActionMasked()) {
                            case MotionEvent.ACTION_DOWN:
                                start=android.os.SystemClock.uptimeMillis();
                                downX=event.getX();downY=event.getY();submenu=false;
                                return true;
                            case MotionEvent.ACTION_MOVE:
                                if(!submenu && downY-event.getY()>dp(36)) {
                                    submenu=true;
                                    PopupMenu popup=new PopupMenu(AdaptiveKeyboardService.this,v);
                                    for(String choice:KeyPriority.alternatives(original,shift||caps))
                                        popup.getMenu().add(choice);
                                    popup.setOnMenuItemClickListener(item -> {
                                        enterCharacter(item.getTitle().toString());return true;
                                    });
                                    popup.show();
                                    target.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                                }
                                return true;
                            case MotionEvent.ACTION_UP:
                                if(!submenu) {
                                    long held=android.os.SystemClock.uptimeMillis()-start;
                                    if(KeyPriority.longHold(held,Math.abs(event.getX()-downX),
                                        Math.max(0,downY-event.getY()))) {
                                        enterLetter(KeyPriority.favorite(original,shift||caps));
                                    } else press(original);
                                }
                                return true;
                            case MotionEvent.ACTION_CANCEL:return true;
                            default:return true;
                        }
                    }
                });
            } else {
                String[] alternates=alternates(original);
                if(alternates!=null) v.setOnLongClickListener(w -> {
                    PopupMenu popup=new PopupMenu(this,v);
                    for(String option:alternates)popup.getMenu().add(option);
                    popup.setOnMenuItemClickListener(item -> {
                        enterCharacter(item.getTitle().toString());return true;
                    });
                    popup.show();return true;
                });
            }
            if(original.equals("⌫"))v.setOnTouchListener((view,event) -> {
                if(event.getAction()==MotionEvent.ACTION_DOWN) {
                    backspaceRepeat=new Runnable() {
                        @Override public void run() {backspace();handler.postDelayed(this,70);}
                    };
                    handler.postDelayed(backspaceRepeat,420);
                } else if(event.getAction()==MotionEvent.ACTION_UP || event.getAction()==MotionEvent.ACTION_CANCEL) {
                    if(backspaceRepeat!=null)handler.removeCallbacks(backspaceRepeat);
                }
                return false;
            });
        }
    }
    /** Capture the editor only once when space becomes a cursor trackpad. */
    private void activateSpaceCursor(View view) {
        if(spaceSwipe==null || activeSpaceKey!=view || spaceSwipe.active())return;
        // Keep downX as the origin. Using the *latest* touch position here
        // silently lost movement made during the long-press delay.
        spaceSwipe.activate(spaceDownX);
        InputConnection connection=typingConnection();
        long started=android.os.SystemClock.elapsedRealtimeNanos();
        spaceCursor=CursorNavigator.begin(connection);
        spaceCaptureNs=android.os.SystemClock.elapsedRealtimeNanos()-started;
        spaceMoveTotalNs=spaceMoveMaxNs=0;spaceMoveCount=0;
        spaceMovedLeft=0;spaceMovedRight=0;
        activeSpaceKey.setText("◀ Cursor ▶");
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    /** Short tap types one space; hold or swipe left/right moves the caret. */
    private boolean spaceTouch(View view,MotionEvent event) {
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN) {
            if(spaceHold!=null)handler.removeCallbacks(spaceHold);
            activeSpaceKey=(TextView)view;
            spacePointerId=event.getPointerId(0);
            // Reset all gesture-derived state on EVERY down, not only when
            // a hold activates; otherwise a swipe could swallow the next tap.
            spaceDragged=false;
            spaceMoveCount=0;
            spaceMovedLeft=spaceMovedRight=0;
            spaceDownX=event.getX(0);spaceLatestX=spaceDownX;
            spaceSwipe=new SpaceSwipe(spaceDownX);
            spaceCursor=null;
            spaceHold=() -> activateSpaceCursor(view);
            handler.postDelayed(spaceHold,330);
            // A keyboard may be inside a scrolling parent. It must not steal
            // the horizontal gesture after ACTION_DOWN.
            if(view.getParent()!=null)view.getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        if(spaceSwipe==null)return true;
        if(action==MotionEvent.ACTION_POINTER_DOWN || action==MotionEvent.ACTION_POINTER_UP) {
            if(action==MotionEvent.ACTION_POINTER_UP &&
                event.getPointerId(event.getActionIndex())==spacePointerId) {
                // The tracked finger left while another remained. This is a
                // cancellation, not an ordinary space tap by the other finger.
                cancelSpaceGesture();
                if(view.getParent()!=null)view.getParent().requestDisallowInterceptTouchEvent(false);
            }
            return true;
        }
        if(action==MotionEvent.ACTION_MOVE) {
            int pointer=event.findPointerIndex(spacePointerId);
            if(pointer<0)return true;
            spaceLatestX=event.getX(pointer);
            if(Math.abs(spaceLatestX-spaceDownX)>dp(20)) {
                spaceDragged=true;
                if(!spaceSwipe.active())activateSpaceCursor(view);
            }
            // A stationary hold with small finger jitter is still a tap;
            // require deliberate movement before moving the caret.
            if(spaceSwipe.active() && spaceDragged) {
                int delta=spaceSwipe.move(spaceLatestX,dp(12));
                if(delta!=0) {
                    InputConnection connection=typingConnection();
                    long started=android.os.SystemClock.elapsedRealtimeNanos();
                    boolean moved=CursorNavigator.move(connection,spaceCursor,delta);
                    long took=android.os.SystemClock.elapsedRealtimeNanos()-started;
                    spaceMoveTotalNs+=took;
                    spaceMoveMaxNs=Math.max(spaceMoveMaxNs,took);
                    spaceMoveCount++;
                    if(moved) {
                        if(delta<0)spaceMovedLeft-=delta;
                        else spaceMovedRight+=delta;
                        recentEvent=null;
                    }
                }
            }
            return true;
        }
        if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
            if(spaceHold!=null)handler.removeCallbacks(spaceHold);
            // After the hold threshold the spacebar is in cursor mode,
            // even if the finger did not travel. Only a short tap types.
            boolean dragging=spaceSwipe.active() || spaceDragged || spaceMoveCount>0;
            boolean typeSpace=spaceSwipe.shouldCommitSpaceOnRelease(
                spaceDragged || spaceMoveCount>0,action!=MotionEvent.ACTION_UP);
            CursorNavigator.Gesture finished=spaceCursor;
            if(view.getParent()!=null)view.getParent().requestDisallowInterceptTouchEvent(false);
            spaceSwipe=null;spaceHold=null;spaceCursor=null;
            spacePointerId=MotionEvent.INVALID_POINTER_ID;
            spaceDragged=false;
            if(activeSpaceKey!=null)activeSpaceKey.setText("Leerzeichen");
            activeSpaceKey=null;
            if(typeSpace)enterDelimiter(" ");
            else {
                android.util.Log.i("KeyboardCursor","drag completed: left="+spaceMovedLeft+
                    " right="+spaceMovedRight+" session="+(finished!=null&&finished.hasSnapshot()?"indexed":"dpads")+
                    " finalOffset="+(finished==null?-1:finished.position())+
                    " initialSnapshotMs="+(spaceCaptureNs/1_000_000.0)+
                    " maxMotionMs="+(spaceMoveMaxNs/1_000_000.0)+
                    " avgMotionMs="+(spaceMoveCount==0?0:spaceMoveTotalNs/spaceMoveCount/1_000_000.0));
                refreshSuggestions();
            }
            return true;
        }
        return true;
    }

    private String[] alternates(String c) {
        switch(c) {
            case "a": return new String[]{"ä","á","à","â","ã","å","æ"};
            case "o": return new String[]{"ö","ó","ò","ô","ø","œ"};
            case "u": return new String[]{"ü","ú","ù","û"};
            case "s": return new String[]{"ß","§","ś"};
            case "e": return new String[]{"é","è","ê","ë","€"};
            case "i": return new String[]{"í","ì","î","ï"};
            case "c": return new String[]{"ç","©"};
            case "n": return new String[]{"ñ"};
            case "-": return new String[]{"–","—","−"};
            case ".": return new String[]{"…","?","!"};
            case ",": return new String[]{";",":"};
            default: return null;
        }
    }
    private void press(String key) {
        switch(key) {
            case "⇧":
                shiftController.press(android.os.SystemClock.uptimeMillis());
                synchronizeShift();
                restyleCurrentPredictions();
                break;
            case "⌫":backspace();break;
            case "?123":mode="symbols";renderKeyboard();refreshSuggestions();break;
            case "ABC":mode="letters";renderKeyboard();refreshSuggestions();break;
            case "☻":showMode("emoji");break;
            case "Leerzeichen":enterDelimiter(" ");break;
            case "↵":enterDelimiter("\n");break;
            default:
                enterCharacter((shift||caps)?(key.equals("ß")?"ẞ":key.toUpperCase(Locale.GERMAN)):key);
        }
    }
    private void enterCharacter(String text) {
        if(Character.isLetter(text.codePointAt(0)) || "'".equals(text) || "’".equals(text))
            enterLetter(text);
        else enterDelimiter(text);
    }
    /** A literal letter follows a selected suggestion with exactly one space.
     * The same spacing policy is used for digits in enterDelimiter. Symbols
     * (including apostrophes) never acquire an implicit leading space.
     */
    private void enterLetter(String letter) {
        long startedNs=android.os.SystemClock.elapsedRealtimeNanos();
        InputConnection ic=typingConnection();if(ic==null)return;
        // Most keystrokes have no virtual separator: commit them immediately
        // without querying the editor. Check the caret only after a suggestion.
        String insertion=letter;
        String before="";
        if(selectionSpacing.hasPendingManualBoundary() &&
            Character.isLetterOrDigit(letter.codePointAt(0))) {
            CharSequence beforeText=ic.getTextBeforeCursor(500,0);
            if(beforeText!=null) {
                before=beforeText.toString();
                CharSequence selected=ic.getSelectedText(0);
                boolean replacingSelection=selected!=null && selected.length()>0;
                insertion=selectionSpacing.manualCharacter(before,letter,replacingSelection);
            }
        }
        boolean addedSpace=!letter.equals(insertion);
        boolean learn=learnsMessageText();
        if(learn)reopenSavedDraft(ic);
        boolean inserted=ic.commitText(insertion,1);
        if(!inserted)return;
        if(learn) {
            if(addedSpace) {
                // The generated boundary is part of this single editor commit.
                // Treat it as a real word separator in local learning state.
                database.recordSpacing("typed_after_suggestion","word",true);
                draft.separator(before," ");
            }
            if(!spacingPendingSymbol.isEmpty() && Character.isLetter(letter.codePointAt(0)))
                database.recordSpacing("after_symbol",spacingPendingSymbol,false);
            draft.append(letter);
        }
        spacingPendingSymbol="";
        selectionSpacing.clear();
        symbolRun.clear();
        long committedNs=android.os.SystemClock.elapsedRealtimeNanos()-startedNs;
        uiCommitTotalNs+=committedNs;uiCommitMaxNs=Math.max(uiCommitMaxNs,committedNs);
        recentEvent=null;
        if(!letter.equals("'")&&!letter.equals("’")) {
            shiftController.consumeLetter();
            if(gifField==null && info!=null && EditorPolicy.allowsAutoShift(editorKind) &&
                (info.inputType & InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)!=0)
                shiftController.automatic(true);
            synchronizeShift();
        }
        refreshSuggestions();
        recordInputTime(startedNs);
    }
    private void catchupTyped(PredictionModel.Event event,String surface) {
        if(modelCatchupEnabled && event!=null)
            modelCatchup.add(model -> model.learnTyped(surface,event.previous,event.beforePrevious));
    }
    private void catchupChoice(PredictionModel.Event event,String surface) {
        if(modelCatchupEnabled && event!=null)
            modelCatchup.add(model -> model.learnSelection(event.prefix,surface,
                event.previous,event.beforePrevious));
    }
    private void catchupUndo(PredictionModel.Event event) {
        if(modelCatchupEnabled && event!=null)
            modelCatchup.add(model -> model.undo(event));
    }
    private void recordInputTime(long startedNs) {
        long nanos=android.os.SystemClock.elapsedRealtimeNanos()-startedNs;
        uiKeyTotalNs+=nanos;uiKeyMaxNs=Math.max(uiKeyMaxNs,nanos);uiKeyCount++;
        if(uiKeyCount%25==0)android.util.Log.i("KeyboardPerf",
            "keys="+uiKeyCount+" mean_input_ms="+
                (uiKeyTotalNs/uiKeyCount/1_000_000.0)+" max_input_ms="+
                (uiKeyMaxNs/1_000_000.0)+" mean_commit_ms="+
                (uiCommitTotalNs/uiKeyCount/1_000_000.0)+" max_commit_ms="+
                (uiCommitMaxNs/1_000_000.0)+" selection_events="+uiSelectionUpdates+
                " snapshots="+uiSnapshotCount+" mean_snapshot_ms="+
                (uiSnapshotCount==0?0:uiSnapshotTotalNs/uiSnapshotCount/1_000_000.0)+
                " max_snapshot_ms="+(uiSnapshotMaxNs/1_000_000.0));
    }
    private void enterDelimiter(String symbol) {
        if(gifField!=null && symbol.equals("\n")) {searchGif();return;}
        InputConnection ic=typingConnection();if(ic==null)return;
        CharSequence before=ic.getTextBeforeCursor(500,0);
        String left=before==null?"":before.toString();
        // Snapshot this before Space/Enter clear the pending boundary.
        // Otherwise an already accepted word is counted again as typed.
        final boolean alreadyConfirmed=selectionSpacing.matches(left);
        // Digits use the same deferred boundary as literal letters. Unlike
        // punctuation, a number typed after a chosen word starts a new token.
        boolean numberKey=symbol.codePointCount(0,symbol.length())==1 &&
            Character.isDigit(symbol.codePointAt(0));
        CharSequence selection=numberKey?ic.getSelectedText(0):null;
        String insertion=numberKey?selectionSpacing.manualCharacter(left,symbol,
            selection!=null && selection.length()>0):symbol;
        boolean addedNumberSpace=numberKey && !symbol.equals(insertion);
        if(" ".equals(symbol)) {
            if(learnsMessageText() && !spacingPendingSymbol.isEmpty())
                database.recordSpacing("after_symbol",spacingPendingSymbol,true);
            if(learnsMessageText() && selectionSpacing.pendingWord(left))
                database.recordSpacing("manual_after_suggestion","word",true);
            if(learnsMessageText() && left.endsWith(" "))
                database.recordSpacing("manual_extra_space","word",true);
            spacingPendingSymbol="";
            selectionSpacing.clear();
        } else if("\n".equals(symbol)) {
            spacingPendingSymbol="";selectionSpacing.clear();
        }
        TextContext c=TextContext.fromBeforeCursor(before);
        if(learnsMessageText()) {
            TextContext authored=draft.finish();
            if((before==null || before.length()==0) && authored!=null)c=authored;
            CharSequence selected=ic.getSelectedText(0);
            if(!c.prefix.isEmpty() && isAtWordEnd(ic) && (selected==null || selected.length()==0) &&
                !alreadyConfirmed && !TypedWordDraft.same(savedDraftContext,c)) {
                recentEvent=saveTyped(c);recentSurface=c.prefix;recentAt=System.currentTimeMillis();
                if(recentEvent!=null && before!=null)rememberToken(personalPreviousToken(before.toString()),c.prefix);
            }
            clearSavedDraft();draft.separator(before,insertion);
        }
        if(symbol.equals("\n")) {
            symbolRun.clear();
            int action=info==null?0:(info.imeOptions & EditorInfo.IME_MASK_ACTION);
            boolean multiline=info!=null&&(info.inputType&InputType.TYPE_TEXT_FLAG_MULTI_LINE)!=0;
            if(action!=EditorInfo.IME_ACTION_NONE && action!=EditorInfo.IME_ACTION_UNSPECIFIED && !multiline) {
                ic.performEditorAction(action);
            } else ic.commitText("\n",1);
            updateAutoShiftFromText((before==null?"":before.toString())+"\n");
        } else {
            // A spacebar tap must always insert a space, including after another space.
            // Suggestions already handle their own trailing-space policy.
            // Ordinary keys emit exactly their chosen character. In particular,
            // punctuation must not silently delete spaces the user typed.
            boolean inserted=ic.commitText(insertion,1);
            if(inserted && addedNumberSpace && learnsMessageText())
                database.recordSpacing("typed_after_suggestion","word",true);
            if(inserted && TokenHistory.isSymbol(symbol)) {
                if(learnsMessageText()) {
                    if(GrammarTokens.activeSymbol(left).isEmpty() && !left.isEmpty())
                        database.recordSpacing("before_symbol",symbol,
                            Character.isWhitespace(left.charAt(left.length()-1)));
                    symbolRun.append(left,symbol,tokenHistory,this::persistTokenChange);
                }
                selectionSpacing.committedSymbol(left,symbol,0);
                spacingPendingSymbol=GrammarTokens.activeSymbol(left+symbol);
            } else {
                symbolRun.clear();
                if(!" ".equals(symbol)) {selectionSpacing.clear();spacingPendingSymbol="";}
            }
            // Use the actual committed text, including a deferred number boundary.
            updateAutoShiftFromText(left+insertion);
        }
        String nextMode=KeyboardLayoutPolicy.afterDelimiter(mode,symbol);
        if(!nextMode.equals(mode)) {
            mode=nextMode;
            renderKeyboard();
        }
        refreshSuggestions();
    }
    private boolean isAtWordEnd(InputConnection ic) {
        CharSequence after=ic.getTextAfterCursor(1,0);
        return after==null || after.length()==0 || !Character.isLetter(after.charAt(0));
    }
    private void backspace() {
        selectionSpacing.clear();spacingPendingSymbol="";
        InputConnection ic=typingConnection();if(ic==null)return;
        CharSequence selection=ic.getSelectedText(0);
        if(learnsMessageText()) {
            if(selection==null || selection.length()==0)reopenSavedDraft(ic);
            else clearSavedDraft();
            draft.backspace(selection!=null && selection.length()>0);
        }
        CharSequence before=ic.getTextBeforeCursor(Math.max(120,recentSurface.length()+2),0);
        if(selection!=null && selection.length()>0) {
            symbolRun.clear();
            ic.commitText("",1);
            recentEvent=null;
        } else if(before!=null && before.length()>0) {
            // Removing just the delimiter does NOT reject an accepted suggestion.
            // Retract learning only when the user actually starts removing that word.
            boolean deletingFromConfirmedWord = recentEvent!=null &&
                System.currentTimeMillis()-recentAt<3500 && !typingSensitive() && !privateMode &&
                !recentSurface.isEmpty() && before.toString().endsWith(recentSurface);
            if(deletingFromConfirmedWord) {
                predictions.undo(recentEvent);
                catchupUndo(recentEvent);
                database.persist(recentEvent,recentSurface,-1);
            }
            if (deletingFromConfirmedWord) recentEvent=null;
            if(ic.deleteSurroundingText(1,0) && learnsMessageText())
                symbolRun.afterBackspace(before.toString(),tokenHistory,this::persistTokenChange);
            else symbolRun.clear();
        } else if(gifField==null) {
            symbolRun.clear();
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DEL));
        }
        refreshSuggestions();
    }
    private void arrow(int keycode) {
        selectionSpacing.clear();spacingPendingSymbol="";
        symbolRun.clear();
        InputConnection ic=typingConnection();if(ic==null)return;
        int by=keycode==KeyEvent.KEYCODE_DPAD_LEFT?-1:1;
        if(learnsMessageText())finishTypedDraft();
        draft.reset();
        CursorNavigator.move(ic,by);
        if(Build.VERSION.SDK_INT>=31)ic.setImeConsumesInput(false);
        recentEvent=null;refreshSuggestions();
    }
    private void toast(String text) {Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    private void panelHeader(String title,Runnable back) {
        panel.setVisibility(View.VISIBLE);
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(row,new LinearLayout.LayoutParams(-1,dp(38)));
        TextView name=button(title,15,0xff24313c,36);
        row.addView(name,new LinearLayout.LayoutParams(0,dp(36),1));
        TextView close=button("ABC",16,KEY,36);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(66),dp(36));p.leftMargin=dp(4);
        row.addView(close,p);close.setOnClickListener(v->back.run());
    }
    private void showEmojiPanel() {
        panelHeader("Emojis",() -> showMode("letters"));
        String[] categories={"Gesichter","Herzen","Hände","Tiere","Essen","Symbole"};
        String[][] emoji={
            {"😀","😃","😄","😁","😆","😅","😂","🤣","😊","🙂","🙃","😉","😍","🥰","😘","😎","🤔","😐","😢","😭","😡","🤯","😴","🤢","🥳","🤩","😇","😏","🥺","🫠","🙄","😬","😋","🤗","😜","🤓"},
            {"❤️","🧡","💛","💚","💙","💜","🖤","🤍","🤎","💕","💞","💓","💗","💖","💘","💝","💔","❤️‍🔥","💯","💫","✨"},
            {"👍","👎","👌","✌️","🤞","🤟","🤘","👏","🙌","👋","🙏","💪","🤝","🤌","👉","👈","👆","👇","✍️","👀","🫶"},
            {"🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐨","🐯","🦁","🐮","🐷","🐸","🐵","🐦","🐧","🦄","🐝","🦋","🐢","🐙"},
            {"🍎","🍐","🍓","🍉","🍌","🥑","🥕","🥨","🍞","🧀","🍕","🍔","🍟","🌭","🌮","🍣","🍩","🍪","🍰","☕","🍺","🍷"},
            {"✅","❌","⚠️","❓","❗","🔥","⭐","🌟","🎉","🎂","🎁","🎶","💬","📱","💻","🚗","🏠","🌍","⏰","🔒","📌","💡"}
        };
        HorizontalScrollView tabs=new HorizontalScrollView(this);tabs.setHorizontalScrollBarEnabled(false);
        LinearLayout tabRow=new LinearLayout(this);tabs.addView(tabRow);
        panel.addView(tabs,new LinearLayout.LayoutParams(-1,dp(40)));
        ScrollView scroller=new ScrollView(this);
        panel.addView(scroller,new LinearLayout.LayoutParams(-1,dp(220)));
        GridLayout grid=new GridLayout(this);grid.setColumnCount(7);scroller.addView(grid);
        for(int i=0;i<categories.length;i++) {
            final int idx=i;
            TextView tab=button(categories[i],13,KEY,34);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(77),dp(34));p.setMargins(dp(2),0,dp(2),0);
            tabRow.addView(tab,p);
            tab.setOnClickListener(v->fillEmojiGrid(grid,emoji[idx]));
        }
        fillEmojiGrid(grid,emoji[0]);
    }
    private void fillEmojiGrid(GridLayout grid,String[] icons) {
        grid.removeAllViews();
        for(String emoji:icons) {
            TextView v=button(emoji,23,KEY,44);
            GridLayout.LayoutParams p=new GridLayout.LayoutParams();p.width=dp(45);p.height=dp(45);
            p.setMargins(dp(2),dp(2),dp(2),dp(2));grid.addView(v,p);
            v.setOnClickListener(w -> {
                if(TokenHistory.isSymbol(emoji))enterDelimiter(emoji);
                else {
                    selectionSpacing.clear();spacingPendingSymbol="";
                    InputConnection ic=typingConnection();if(ic!=null)ic.commitText(emoji,1);
                }
            });
        }
    }
    private void clipboardChanged() {
        if("clipboard".equals(mode) && panel!=null)showClipboardPanel();
        else captureClipboard();
    }

    private void captureClipboard() {
        if(clipboardManager==null)return;
        try {
            ClipDescription description=clipboardManager.getPrimaryClipDescription();
            if(description==null)return;
            if(privateMode) {
                skippedClipboardTime=description.getTimestamp();
                return;
            }
            if(description.getTimestamp()==skippedClipboardTime || !description.hasMimeType("text/*") ||
                (description.getExtras()!=null &&
                 description.getExtras().getBoolean("android.content.extra.IS_SENSITIVE",false)))return;
            ClipData data=clipboardManager.getPrimaryClip();
            if(data==null || data.getItemCount()==0)return;
            ClipDescription actual=data.getDescription();
            if(actual.getExtras()!=null &&
                actual.getExtras().getBoolean("android.content.extra.IS_SENSITIVE",false))return;
            StringBuilder combined=new StringBuilder();
            for(int i=0;i<data.getItemCount();i++) {
                CharSequence value=data.getItemAt(i).getText();
                if(value==null || value.length()==0)continue;
                if(combined.length()>0)combined.append('\n');
                combined.append(value);
            }
            if(combined.length()==0)return;
            String text=combined.toString();
            if(actual.getTimestamp()==lastClipboardTime && text.equals(lastClipboardText))return;
            lastClipboardTime=actual.getTimestamp();lastClipboardText=text;
            database.saveClip(text);
        } catch(SecurityException unavailable) {
            // The currently selected IME may read the clipboard when Android allows it.
        }
    }

    private void showClipboardPanel() {
        panel.setVisibility(View.VISIBLE);
        captureClipboard();
        final int revision=++clipboardRevision;
        database.readClipboard(entries -> handler.post(() -> {
            if(active!=this || revision!=clipboardRevision || !"clipboard".equals(mode))return;
            panel.removeAllViews();
            ScrollView history=new ScrollView(this);
            panel.addView(history,new LinearLayout.LayoutParams(-1,dp(220)));
            LinearLayout list=new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);history.addView(list);
            if(entries.isEmpty())list.addView(button("Noch kein kopierter Text",14,BG,44));
            for(String clip:entries) {
                String preview=clip.length()>300?clip.substring(0,300)+"…":clip;
                TextView row=button(preview,15,KEY,44);
                row.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                row.setMaxLines(2);row.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.setPadding(dp(10),0,dp(10),0);
                LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,dp(48));
                size.bottomMargin=dp(2);list.addView(row,size);
                row.setOnClickListener(v -> {
                    InputConnection target=typingConnection();
                    if(target!=null && target.commitText(clip,1)) {
                        selectionSpacing.clear();spacingPendingSymbol="";
                        symbolRun.clear();
                        draft.reset();clearSavedDraft();
                        recentEvent=null;
                        // Stay in clipboard mode after every successful insertion.
                        // A user can paste repeatedly until pressing Back explicitly.
                        refreshSuggestions();
                    }
                });
            }
        }));
    }

    private void showGifPanel() {
        gifProvider=GifSources.initialProvider(!getSharedPreferences("keyboard_settings",0)
            .getString("giphy_key","").isEmpty());
        gifRating=getSharedPreferences("keyboard_settings",0).getString("giphy_rating","r");
        gifPane.removeAllViews();
        gifPane.setVisibility(View.VISIBLE);
        LinearLayout row=new LinearLayout(this);
        gifPane.addView(row,new LinearLayout.LayoutParams(-1,dp(40)));
        gifField=new EditText(this) {
            @Override protected void onSelectionChanged(int start,int end) {
                super.onSelectionChanged(start,end);
                if(this==gifField)refreshSuggestions();
            }
            @Override protected void onTextChanged(CharSequence text,int start,int before,int count) {
                super.onTextChanged(text,start,before,count);
                if(this==gifField && gifResults!=null) {
                    clearGifResults();
                    refreshSuggestions();
                }
            }
        };
        gifField.setSingleLine();
        gifField.setTextSize(16);gifField.setTextColor(TEXT);gifField.setHintTextColor(0xffc7d1dc);
        gifField.setHint("GIFs suchen");gifField.setPadding(dp(10),0,dp(6),0);
        gifField.setBackground(background(KEY));gifField.setShowSoftInputOnFocus(false);
        gifField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        gifField.setOnEditorActionListener((field,id,event)->{searchGif();return true;});
        row.addView(gifField,new LinearLayout.LayoutParams(0,-1,1));
        providerButton=button(providerLabel()+" ▾",12,KEY,38);
        providerButton.setContentDescription("GIF-Anbieter wählen");
        row.addView(providerButton,new LinearLayout.LayoutParams(-2,-1));
        providerButton.setPadding(dp(8),0,dp(8),0);
        providerButton.setOnClickListener(v -> {
            PopupMenu menu=new PopupMenu(this,providerButton);
            String[] names={"Reaktionen","GIPHY","Tenor-Web","GIPHY-Web","Archiv"};
            String[] providers={"reactions","giphy","tenorweb","giphyweb","commons"};
            for(int i=0;i<names.length;i++)menu.getMenu().add(0,i,0,names[i]);
            menu.setOnMenuItemClickListener(item -> {
                gifProvider=providers[item.getItemId()];
                providerButton.setText(providerLabel()+" ▾");clearGifResults();return true;
            });
            menu.show();
        });
        TextView search=button("⌕",21,KEY,38);search.setContentDescription("GIFs suchen");
        row.addView(search,new LinearLayout.LayoutParams(dp(44),-1));
        search.setOnClickListener(v -> searchGif());
        gifStatus=button("",12,BG,22);
        gifStatus.setVisibility(View.GONE);
        gifPane.addView(gifStatus,new LinearLayout.LayoutParams(-1,dp(24)));
        gifScroll=new ScrollView(this);
        gifScroll.setVisibility(View.GONE);
        gifPane.addView(gifScroll,new LinearLayout.LayoutParams(-1,dp(109)));
        gifResults=new LinearLayout(this);gifResults.setOrientation(LinearLayout.VERTICAL);
        gifScroll.addView(gifResults,new ScrollView.LayoutParams(-1,-2));
        gifScroll.setOnScrollChangeListener((v,x,y,oldX,oldY)-> {
            if(y>oldY && !v.canScrollVertically(1) && "giphy".equals(gifProvider) && gifHasMore)
                searchGif(true);
        });
        gifField.requestFocus();
        gifConnection=gifField.onCreateInputConnection(new EditorInfo());
        gifHost=getCurrentInputConnection();
        if(Build.VERSION.SDK_INT>=31 && gifHost!=null)gifHost.setImeConsumesInput(true);
        clearGifResults();
        updateAutoShiftFromText("");
        updatePredictionRowVisibility();
    }

    private boolean gifHasMore;
    private String providerLabel() {
        switch(gifProvider) {
            case "giphy":return "Powered by GIPHY";
            case "commons":return "Archiv";
            case "tenorweb":return "Tenor-Web";
            case "giphyweb":return "GIPHY-Web";
            default:return "Reaktionen";
        }
    }
    private void clearGifResults() {
        searchRevision++;gifOffset=0;gifGridCells=0;gifHasMore=false;
        gifResults.removeAllViews();gifScroll.scrollTo(0,0);
        gifScroll.setVisibility(View.GONE);gifStatus.setText("");gifStatus.setVisibility(View.GONE);
    }
    private void openTenorWeb() {openGifWebsite("tenorweb");}
    private void openGiphyWeb() {openGifWebsite("giphyweb");}
    private void openGifWebsite(String provider) {
        // No API key or scraping. Explicitly open the provider's normal public
        // search page; media selection and browser sharing happen on the site.
        String slug=GifSources.slug(gifField.getText().toString());
        Uri.Builder uri=new Uri.Builder().scheme("https")
            .authority(GifSources.websiteHost(provider)).appendPath("search");
        uri.appendPath(provider.equals("giphyweb")?slug:slug+"-gifs");
        Intent intent=new Intent(Intent.ACTION_VIEW,uri.build());
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {requestHideSelf(0);startActivity(intent);}
        catch(Exception e) {gifStatus.setText("GIF-Website konnte im Browser nicht geöffnet werden.");}
    }
    private void searchGif() {searchGif(false);}
    private void searchGif(boolean more) {
        if(gifField==null)return;
        final String query=gifField.getText().toString().trim();
        gifStatus.setVisibility(View.VISIBLE);gifHasMore=false;
        final String provider=gifProvider;
        if(provider.equals("tenorweb")) {
            if(more)gifStatus.setText("Mehr Ergebnisse gibt es auf der Tenor-Webseite.");
            else openTenorWeb();
            return;
        }
        if(provider.equals("giphyweb")) {
            if(more)gifStatus.setText("Mehr Ergebnisse gibt es auf der GIPHY-Webseite.");
            else openGiphyWeb();
            return;
        }
        final String key=getSharedPreferences("keyboard_settings",0).getString("giphy_key","");
        final String rating=gifRating;
        if(provider.equals("commons") && query.isEmpty()) {
            gifStatus.setText("Wikimedia benötigt einen Suchbegriff. Für Reaktions-GIFs GIPHY verwenden.");
            return;
        }
        if(provider.equals("giphy") && key.isEmpty()) {
            gifStatus.setText("GIPHY: API-Schlüssel in Einstellungen eintragen.");
            return;
        }
        if(more && !provider.equals("giphy")) {
            gifStatus.setText("Weitere Seiten nur mit GIPHY verfügbar.");
            return;
        }
        final int offset=more?gifOffset+24:0;
        final int request=++searchRevision;
        gifStatus.setText(more?"Weitere GIFs werden geladen":"GIF-Suche läuft: "+query);
        if(!more){gifResults.removeAllViews();gifGridCells=0;gifOffset=0;}
        gifPreviewsExpected=0;gifPreviewsLoaded=0;gifPreviewsFailed=0;
        searchWorker.execute(() -> {
            try {
                List<GiphySearch.Gif> results=provider.equals("giphy")?
                    GiphySearch.searchGiphy(key,query,rating,offset):provider.equals("reactions")?
                    ReactionGifFeed.search(query):GiphySearch.searchOpenverse(query);
                handler.post(() -> {
                    if(request!=searchRevision||gifField==null)return;
                    gifOffset=offset;
                    gifPreviewsExpected=results.size();
                    gifStatus.setText(results.isEmpty()?"Keine Treffer in "+
                        (provider.equals("giphy")?"GIPHY":provider.equals("reactions")?"ReactionGIFs":"Wikimedia"):
                        "GIFs: "+results.size()+" geladen · Vorschau läuft");
                    for(GiphySearch.Gif gif:results)addGifPreview(gif,request);
                    gifHasMore=provider.equals("giphy") && results.size()==24;
                    gifScroll.setVisibility(gifGridCells>0?View.VISIBLE:View.GONE);
                });
            } catch(Exception error) {
                handler.post(() -> {if(request==searchRevision&&gifField!=null)
                    gifStatus.setText(GiphySearch.userErrorMessage(error));});
            }
        });
    }
    private void updateGifPreviewProgress(int request, boolean success) {
        if(request!=searchRevision || gifField==null || gifStatus==null)return;
        if(success)gifPreviewsLoaded++;else gifPreviewsFailed++;
        String status=gifStatus.getText().toString();
        // Image loading may continue after an explicit share/copy action;
        // it must not overwrite the more important share/copy result.
        if(!status.startsWith("GIFs:") && !status.startsWith("Vorschau"))return;
        int finished=gifPreviewsLoaded+gifPreviewsFailed;
        if(finished==gifPreviewsExpected && gifPreviewsLoaded==0)
            gifStatus.setText("GIFs gefunden, Vorschau nicht verfügbar. Titel antippen oder erneut suchen.");
        else if(finished==gifPreviewsExpected && gifPreviewsFailed==0)
            gifStatus.setVisibility(View.GONE);
        else gifStatus.setText("Vorschau "+finished+"/"+gifPreviewsExpected+
            (gifPreviewsFailed>0?" · "+gifPreviewsFailed+" nicht geladen":""));
    }

    private void addGifPreview(GiphySearch.Gif gif,int request) {
        FrameLayout tile=new FrameLayout(this);
        tile.setBackground(background(KEY));
        tile.setContentDescription(gif.title+" · "+gif.attribution);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(105),1);
        p.setMargins(dp(2),dp(2),dp(2),dp(2));
        LinearLayout row;
        if(gifGridCells%3==0) {
            row=new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            gifResults.addView(row,new LinearLayout.LayoutParams(-1,dp(109)));
        } else row=(LinearLayout)gifResults.getChildAt(gifResults.getChildCount()-1);
        row.addView(tile,p);
        gifGridCells++;
        ImageView imageView=new ImageView(this);
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imageView.setImageResource(android.R.drawable.ic_menu_gallery);
        tile.addView(imageView,new FrameLayout.LayoutParams(-1,-1));
        TextView name=button(gif.title,10,0xd522323d,23);
        name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,dp(23),Gravity.BOTTOM);
        tile.addView(name,lp);
        tile.setOnClickListener(w->sendGif(gif));
        tile.setOnLongClickListener(w -> {
            PopupMenu popup=new PopupMenu(this,tile);
            popup.getMenu().add("GIF als Datei teilen").setOnMenuItemClickListener(item -> {
                sendGif(gif,true);return true;
            });
            popup.getMenu().add("GIF in Zwischenablage kopieren").setOnMenuItemClickListener(item -> {
                copyGif(gif);return true;
            });
            popup.show();return true;
        });
        network.execute(() -> {
            if(request!=searchRevision || gifField==null)return;
            byte[] preview=previewCache.get(gif.thumbnail);
            if(preview==null) {
                try {
                    int limit=gif.thumbnail.equals(gif.original)?8_000_000:1_500_000;
                    preview=GiphySearch.requestPreview(gif.thumbnail,limit);
                } catch(Exception thumbFailure) {
                    try {if(!gif.thumbnail.equals(gif.original))
                        preview=GiphySearch.requestPreview(gif.original,1_800_000);}
                    catch(Exception sourceFailure) {
                        android.util.Log.w("KontextTastatur","GIF preview unavailable: "+
                            GiphySearch.userErrorMessage(sourceFailure));
                    }
                }
                if(preview!=null)previewCache.put(gif.thumbnail,preview);
            }
            final byte[] imageBytes=preview;
            handler.post(() -> {
                if(request!=searchRevision || gifField==null)return;
                boolean success=false;
                if(imageBytes!=null) {
                    try {
                        if(Build.VERSION.SDK_INT>=28) {
                            Drawable image=ImageDecoder.decodeDrawable(
                                ImageDecoder.createSource(ByteBuffer.wrap(imageBytes)),
                                (decoder,info,source)-> {
                                    android.util.Size size=info.getSize();
                                    int longest=Math.max(size.getWidth(),size.getHeight());
                                    if(longest>256) {
                                        double factor=256.0/longest;
                                        decoder.setTargetSize(Math.max(1,(int)(size.getWidth()*factor)),
                                            Math.max(1,(int)(size.getHeight()*factor)));
                                    }
                                });
                            imageView.setImageDrawable(image);
                            if(image instanceof AnimatedImageDrawable)
                                ((AnimatedImageDrawable)image).start();
                        } else imageView.setImageBitmap(
                            android.graphics.BitmapFactory.decodeByteArray(imageBytes,0,imageBytes.length));
                        success=true;
                    } catch(Exception invalid) {
                        android.util.Log.w("KontextTastatur","GIF decode failed",invalid);
                    }
                }
                updateGifPreviewProgress(request,success);
            });
        });
    }
    private void sendGif(GiphySearch.Gif gif) { sendGif(gif,false); }

    private void copyGif(GiphySearch.Gif gif) {
        gifStatus.setVisibility(View.VISIBLE);
        gifStatus.setText("GIF wird für die Zwischenablage geladen …");
        sendWorker.execute(() -> {
            try {
                File file=GiphySearch.cacheGif(getCacheDir(),gif);
                handler.post(() -> {
                    try {
                        Uri uri=GifSharing.uriFor(this,file.getName());
                        GifSharing.copyToClipboard(this,uri,gif.title);
                        gifStatus.setText("GIF als Bild kopiert · Jetzt in der App einfügen");
                    } catch(Exception e) {
                        gifStatus.setText("GIF konnte nicht kopiert werden");
                        android.util.Log.w("KontextTastatur","GIF clipboard failed",e);
                    }
                });
            } catch(Exception e) {
                handler.post(() -> {if(gifStatus!=null)gifStatus.setText("GIF konnte nicht geladen werden");});
            }
        });
    }

    private void sendGif(GiphySearch.Gif gif, boolean forceShare) {
        if(gifField==null)return;
        final int request=searchRevision;
        gifStatus.setVisibility(View.VISIBLE);
        gifStatus.setText("GIF-Datei wird heruntergeladen …");
        sendWorker.execute(() -> {
            try {
                File file=GiphySearch.cacheGif(getCacheDir(),gif);
                handler.post(() -> {
                    // A true editor switch invalidates the query revision. A
                    // same-field restart may legitimately supply a new connection.
                    if(gifField==null || searchRevision!=request)return;
                    Uri uri=GifSharing.uriFor(this,file.getName());
                    InputConnection ic=getCurrentInputConnection();
                    boolean supported=!forceShare && ic!=null && info!=null &&
                        GifDeliveryPolicy.supportsDirectGif(info.contentMimeTypes);
                    boolean committed=false;
                    if(supported) {
                        try {
                            InputContentInfo content=new InputContentInfo(uri,
                                new ClipDescription(gif.title,new String[]{"image/gif"}),
                                gif.link.startsWith("https://")?Uri.parse(gif.link):null);
                            committed=ic.commitContent(content,
                                InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,null);
                        } catch(Exception ex) {
                            android.util.Log.w("KontextTastatur","GIF rich commit failed",ex);
                        }
                    }
                    if(GifDeliveryPolicy.route(committed)==GifDeliveryPolicy.Route.DIRECT_GIF) {
                        gifStatus.setText("GIF als Bild an die App übergeben");
                    } else {
                        try {
                            // A plain EditText does not support image/gif. A real binary
                            // sharesheet can still transfer the GIF; never insert the
                            // Wikimedia landing-page URL as if it were the image.
                            GifSharing.share(this,uri,gif.title);
                            gifStatus.setText("App unterstützt kein direktes GIF. Bild im Teilen-Menü auswählen.");
                        } catch(android.content.ActivityNotFoundException exception) {
                            gifStatus.setText("Keine App zum Teilen von GIFs gefunden");
                        } catch(Exception exception) {
                            gifStatus.setText("GIF-Teilen nicht möglich");
                            android.util.Log.e("KontextTastatur","GIF sharing failed",exception);
                        }
                    }
                });
            } catch(Exception e) {
                handler.post(() -> {if(gifStatus!=null)gifStatus.setText("GIF-Datei konnte nicht geladen werden");});
            }
        });
    }

}
