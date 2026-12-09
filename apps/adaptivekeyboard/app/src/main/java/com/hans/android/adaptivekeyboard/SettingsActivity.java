package com.hans.android.adaptivekeyboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.text.InputType;

/** Simple onboarding and explicit local-data controls. */
public final class SettingsActivity extends Activity {
    private LinearLayout layout;
    private TextView learnedCount;
    private LearningDatabase history;
    private LocalModelStore modelStore;
    private TextView modelStatus, timingStatus;
    private Button modelDownload;
    private CheckBox neuralCheck;
    private final android.os.Handler modelHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable modelPoll=new Runnable(){
        @Override public void run(){
            if(modelStatus==null||isDestroyed())return;
            modelStatus.setText(modelStore.status()+" · "+GemmaEngine.runtimeStatus);
            if(timingStatus!=null&&!timingStatus.hasSelection()&&!timingStatus.isPressed()){
                String latest=PredictionTimings.summary();
                if(!android.text.TextUtils.equals(timingStatus.getText(),latest))timingStatus.setText(latest);
            }
            modelDownload.setText(modelStore.isReady()?"Modell ist verfügbar":
                modelStore.isBusy()&&!modelStore.isPaused()?"Download pausieren":"Download fortsetzen / erneut versuchen");
            modelDownload.setEnabled(!modelStore.isReady());
            modelHandler.postDelayed(this,500);
        }
    };
    /** Copy only local performance metrics and public hardware/runtime
     * attributes, never editor text, learned words, clipboard contents,
     * device identifiers or authentication settings. */
    private void copyDebugReport(){
        ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        if(clipboard==null){
            Toast.makeText(this,"Zwischenablage nicht verfügbar",Toast.LENGTH_SHORT).show();
            return;
        }
        String version="unbekannt";
        try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
        String report="KontextTastatur "+version+" – Leistungsdiagnose\n"+
            "Model: Gemma 3 270M Q8_0\n"+
            "Prediction policy: "+NeuralPredictionMode.fromStored(getSharedPreferences("keyboard_settings",0)
                .getString(NeuralPredictionMode.PREFERENCE,"")).key+"\n"+
            "Android API: "+android.os.Build.VERSION.SDK_INT+"\n"+
            "CPU ABI: "+String.join(", ",android.os.Build.SUPPORTED_ABIS)+"\n"+
            "Available logical processors: "+Runtime.getRuntime().availableProcessors()+"\n"+
            "Inference threads: "+Math.min(3,Runtime.getRuntime().availableProcessors())+"\n"+
            "Model status: "+modelStore.status()+"\n"+
            "Runtime: "+GemmaEngine.runtimeStatus+"\n"+
            "CPU kernel: "+GemmaEngine.runtimeVariant+"\n"+
            "Context chunk: "+GemmaEngine.PREFILL_CHUNK+" tokens\n";
        final String timings=PredictionTimings.debugReport();
        history.readLearningStats(stats->runOnUiThread(()->{
            if(isDestroyed())return;
            try{
                clipboard.setPrimaryClip(ClipData.newPlainText("KontextTastatur Debug",
                    report+"\n"+(stats==null?"Learning statistics unavailable":stats.report())+"\n\n"+timings));
                if(android.os.Build.VERSION.SDK_INT<33)
                    Toast.makeText(this,"Debug-Bericht kopiert",Toast.LENGTH_SHORT).show();
            }catch(RuntimeException e){
                Toast.makeText(this,"Debug-Bericht konnte nicht kopiert werden",Toast.LENGTH_LONG).show();
            }
        }));
    }
    /** Raw context is not included in the ordinary numeric debug report.
     * This separate report is explicitly recorded only in the isolated
     * test editor, previewed, and copied only on a second user action. */
    private void showQualityTrace(){
        String report=PredictionTrace.stopAndReport();
        TextView preview=new TextView(this);
        preview.setTextIsSelectable(true);
        preview.setTextSize(12);
        preview.setPadding(dp(16),dp(10),dp(16),dp(10));
        preview.setText(report);
        ScrollView scroll=new ScrollView(this);scroll.addView(preview);
        new AlertDialog.Builder(this).setTitle("Testprotokoll (enthält Testtext und Wortvorschläge)")
            .setView(scroll).setNegativeButton("Schließen",null)
            .setPositiveButton("Kopieren",(dialog,which)->{
                ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
                if(clipboard==null)return;
                ClipData clip=ClipData.newPlainText("KontextTastatur Testprotokoll",report);
                android.os.PersistableBundle extras=new android.os.PersistableBundle();
                extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
                clip.getDescription().setExtras(extras);
                clipboard.setPrimaryClip(clip);
                Toast.makeText(this,"Testprotokoll kopiert",Toast.LENGTH_SHORT).show();
            }).show();
    }
    private void refreshLearnedCount() {
        if(history!=null)history.readLearningStats(stats->runOnUiThread(()->{
            if(isDestroyed())return;
            boolean paused=getSharedPreferences("keyboard_settings",0).getBoolean("incognito",false);
            String summary=stats==null?"Lernstatistik nicht verfügbar":
                "Gespeicherte Wörter: "+stats.words+"\nGetippte Wörter: "+stats.manual+
                " · Ausgewählte Vorschläge: "+stats.selected+
                "\nGelernte Zeichenfolgen: "+stats.uniqueSymbols+" · Verwendungen: "+stats.symbolUses;
            learnedCount.setText(summary+(paused?" · Privatmodus an":"")+" · Aktualisieren");
        }));
    }
    @Override protected void onResume() {
        super.onResume();refreshLearnedCount();
        if(modelStore!=null){modelStore.ensure();modelHandler.removeCallbacks(modelPoll);modelHandler.post(modelPoll);}
    }
    @Override protected void onPause(){modelHandler.removeCallbacks(modelPoll);super.onPause();}
    @Override protected void onDestroy() {
        modelHandler.removeCallbacks(modelPoll);
        PredictionTrace.clear();if(history!=null)history.close();super.onDestroy();
    }
    private int dp(int v) { return Math.round(getResources().getDisplayMetrics().density*v); }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        layout=new LinearLayout(this); layout.setPadding(dp(22),dp(26),dp(22),dp(24));layout.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(layout); setContentView(scroll);
        label("KontextTastatur",24);
        label("Deutsch QWERTZ. Oben drei statistische Vorschläge, unten drei Gemma-Vorschläge. Die stärksten Treffer stehen jeweils in der Mitte. Wortvorschläge fügen nur bei Bedarf vor dem nächsten Wort ein Leerzeichen ein; Satzzeichen werden direkt angefügt. Bestätigte Wörter und persönliche Leerzeichen-Gewohnheiten werden nur lokal gespeichert.",15);
        action("1. Tastatur in Android aktivieren",() -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        action("2. KontextTastatur auswählen",() -> {
            InputMethodManager imm=(InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm!=null) imm.showInputMethodPicker();
        });
        label("Hier ausprobieren:",16);
        CaretTestEditText input=new CaretTestEditText(this);input.setHint("Ich wollte heute …");
        input.setMinLines(2);input.setGravity(Gravity.TOP);input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        layout.addView(input,new LinearLayout.LayoutParams(-1,dp(95)));
        TextView caretTest=new TextView(this);
        caretTest.setTextSize(13);
        caretTest.setPadding(0,dp(3),0,dp(5));
        layout.addView(caretTest,new LinearLayout.LayoutParams(-1,-2));
        input.setReadout(caretTest);
        label("Isolierter Qualitätstest (ohne Lernen)",16);
        label("Nur dieses separate Testfeld lernt keine Wörter. Starten Sie die Aufzeichnung ausdrücklich, um Testtext, tatsächlichen Modellkontext, Wortkandidaten, Modellbewertungen und Tastendrücke im Arbeitsspeicher zu vergleichen. Nichts wird automatisch gespeichert oder übertragen.",14);
        EditText qualityTest=new EditText(this);
        qualityTest.setId(R.id.quality_test_editor);
        qualityTest.setSaveEnabled(false);
        qualityTest.setHint("Testtext eingeben oder Vorschläge auswählen …");
        qualityTest.setMinLines(2);qualityTest.setGravity(Gravity.TOP);
        qualityTest.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        layout.addView(qualityTest,new LinearLayout.LayoutParams(-1,dp(100)));
        action("Testaufzeichnung starten",()->{
            PredictionTrace.begin();
            qualityTest.requestFocus();
            InputMethodManager imm=(InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
            if(imm!=null)imm.showSoftInput(qualityTest,InputMethodManager.SHOW_IMPLICIT);
            AdaptiveKeyboardService.refreshSettings();
            Toast.makeText(this,"Aufzeichnung nur im isolierten Testfeld aktiv",Toast.LENGTH_SHORT).show();
        });
        action("Testprotokoll ansehen / kopieren",this::showQualityTrace);
        action("Testprotokoll löschen",()->{PredictionTrace.clear();
            Toast.makeText(this,"Testprotokoll gelöscht",Toast.LENGTH_SHORT).show();});
        label("Feldtypen ausprobieren (URL / E-Mail)",15);
        EditText urlTest=new EditText(this);
        urlTest.setHint("https://example.com/path-name");
        urlTest.setSingleLine(true);
        urlTest.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        urlTest.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        layout.addView(urlTest,new LinearLayout.LayoutParams(-1,dp(52)));
        EditText emailTest=new EditText(this);
        emailTest.setHint("user@example.com");
        emailTest.setSingleLine(true);
        emailTest.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        emailTest.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        layout.addView(emailTest,new LinearLayout.LayoutParams(-1,dp(52)));
        label("Neuronale Wortvorhersage (Deutsch und Englisch)",19);
        label("Gemma 3 270M (Google, Q8): ein lokales Sprachmodell für Deutsch und Englisch. Die Tastatur lädt das Modell einmalig (291,5 MB) und prüft die SHA-256-Prüfsumme. Texte und persönliche Wortstatistiken bleiben auf dem Gerät. Bestätigte Wortfolgen haben Vorrang. Vorschläge ersetzen nie automatisch Text. Die obere Zeile bleibt rein statistisch und wird vom LLM nicht verändert. Die untere Zeile zeigt ausschließlich Gemma-Vorschläge; freie Plätze bleiben Funktionsschaltflächen. Das ursprüngliche Gemma-Modell wird wiederverwendet, falls es bereits vorhanden und geprüft ist. Die LFM-Datei bleibt erhalten.",14);
        modelStore=LocalModelStore.get(this);
        modelStatus=new TextView(this);modelStatus.setText(modelStore.status());layout.addView(modelStatus);
        action("Debug-Bericht kopieren",this::copyDebugReport);
        timingStatus=new TextView(this);timingStatus.setTextSize(13);
        timingStatus.setTextIsSelectable(true);
        timingStatus.setText(PredictionTimings.summary());layout.addView(timingStatus);
        modelDownload=new Button(this);modelDownload.setAllCaps(false);modelDownload.setText("Modell laden / fortsetzen");
        modelDownload.setOnClickListener(v->{
            if(modelStore.isBusy()&&!modelStore.isPaused())modelStore.pause();
            else{
                getSharedPreferences("keyboard_settings",0).edit().putBoolean("neural_predictions",true).apply();
                if(neuralCheck!=null&&!neuralCheck.isChecked())neuralCheck.setChecked(true);
                modelStore.resume();AdaptiveKeyboardService.refreshSettings();
            }
            modelHandler.removeCallbacks(modelPoll);modelHandler.post(modelPoll);
        });
        layout.addView(modelDownload,new LinearLayout.LayoutParams(-1,-2));
        action("Gemma 3 Modell und Nutzungsbedingungen",()->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(LocalModelStore.LICENSE_URL)));}
            catch(Exception e){new AlertDialog.Builder(this).setMessage(LocalModelStore.LICENSE_URL).setPositiveButton("OK",null).show();}
        });
        action("Englisches Chime-Modell und Lizenz",() -> {
            Intent i=new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse("https://huggingface.co/lukeslp/chime-sms-2m"));
            try{startActivity(i);}catch(Exception e){new AlertDialog.Builder(this)
                .setMessage("https://huggingface.co/lukeslp/chime-sms-2m")
                .setPositiveButton("OK",null).show();}
        });
        action("Deutsches neuronales Modell und Lizenz",() -> {
            Intent i=new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse("https://huggingface.co/youcoded/next-word-german"));
            try{startActivity(i);}catch(Exception e){new AlertDialog.Builder(this)
                .setMessage("https://huggingface.co/youcoded/next-word-german")
                .setPositiveButton("OK",null).show();}
        });
        CheckBox neural=new CheckBox(this);neuralCheck=neural;
        neural.setText("Lokale neuronale Vorschläge (Gemma 3 270M) verwenden");
        neural.setChecked(getSharedPreferences("keyboard_settings",0).getBoolean("neural_predictions",true));
        neural.setOnCheckedChangeListener((button,checked)-> {
            getSharedPreferences("keyboard_settings",0).edit().putBoolean("neural_predictions",checked).apply();
            if(checked)modelStore.resume();else modelStore.pause();
            AdaptiveKeyboardService.refreshSettings();
        });
        layout.addView(neural);
        label("LLM-Vorhersagemethode",16);
        final Button predictionPolicy=new Button(this);
        predictionPolicy.setAllCaps(false);
        predictionPolicy.setText(NeuralPredictionMode.fromStored(getSharedPreferences("keyboard_settings",0)
            .getString(NeuralPredictionMode.PREFERENCE,"")).label);
        predictionPolicy.setOnClickListener(v->{
            NeuralPredictionMode[] modes=NeuralPredictionMode.values();
            String[] options=new String[modes.length];
            for(int i=0;i<modes.length;i++)options[i]=modes[i].label;
            int current=NeuralPredictionMode.fromStored(getSharedPreferences("keyboard_settings",0)
                .getString(NeuralPredictionMode.PREFERENCE,"")).ordinal();
            new AlertDialog.Builder(this).setTitle("LLM-Vorhersagemethode")
                .setSingleChoiceItems(options,current,(dialog,which)->{
                    NeuralPredictionMode chosen=modes[which];
                    getSharedPreferences("keyboard_settings",0).edit()
                        .putString(NeuralPredictionMode.PREFERENCE,chosen.key).apply();
                    predictionPolicy.setText(chosen.label);
                    PredictionTimings.clear();
                    AdaptiveKeyboardService.refreshSettings();
                    dialog.dismiss();
                }).setNegativeButton("Abbrechen",null).show();
        });
        layout.addView(predictionPolicy,new LinearLayout.LayoutParams(-1,-2));
        label("Direkter Textkontext verwendet den tatsächlichen Text statt eines Häufigkeits-Vorspanns. Der beste LLM-Vorschlag darf mit der Statistik übereinstimmen. Wiederholte Folgen und sehr unwahrscheinliche Alternativen werden begrenzt. Die früheren Gemma-Methoden bleiben zum Vergleich verfügbar. Alle Lernstatistiken bleiben erhalten.",14);
        label("Lernverhalten",19);
        history=new LearningDatabase(this);
        learnedCount=new TextView(this);
        learnedCount.setPadding(0,dp(6),0,dp(6));
        learnedCount.setOnClickListener(v->refreshLearnedCount());
        layout.addView(learnedCount);

        label("Beim Weitertippen wird nichts übernommen. Die Tastatur speichert sowohl selbst getippte Wörter als auch ausgewählte Vorschläge aus beiden Zeilen. Auch das zuletzt selbst getippte Wort wird beim Absenden oder Verlassen einer Nachricht gelernt. Die direkte Methode berücksichtigt persönliche Wortstatistiken bei der Auswahl der tatsächlich vom Modell bewerteten Kandidaten; die obere Zeile bleibt rein statistisch. Nur das ausdrücklich gekennzeichnete isolierte Testfeld ist vom Lernen ausgenommen. Der vollständige Text wird nicht gespeichert; nur lokale Wort- und Übergangsstatistiken. Passwörter, URLs, E-Mail-Adressen und private Felder werden von der persönlichen Lernstatistik ausgeschlossen.",14);
        action("Privatmodus umschalten",() -> {
            boolean newValue=!getSharedPreferences("keyboard_settings",0).getBoolean("incognito",false);
            getSharedPreferences("keyboard_settings",0).edit().putBoolean("incognito",newValue).apply();
            AdaptiveKeyboardService.refreshSettings();refreshLearnedCount();
            new AlertDialog.Builder(this).setMessage(newValue?"Privatmodus an. Es wird nichts gelernt.":"Privatmodus aus. Lernen bei bestätigten Wörtern aktiv.").setPositiveButton("OK",null).show();
        });
        label("GIF-Suche: Reaktionen statt Wikimedia-Animationen",19);
        label("ReactionGIFs liefert Reaktionen direkt in der Tastatur, ohne Konto und ohne Schlüssel. Englische Suchbegriffe funktionieren am besten. GIPHY ist mit eigenem Schlüssel ebenfalls verfügbar. Nur ausdrücklich gestartete GIF-Suchbegriffe verlassen das Gerät; der Modell-Download sendet keinen Eingabetext.",14);
        action("Kostenlosen GIPHY-Schlüssel erstellen",() -> {
            Intent browser=new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse("https://developers.giphy.com/"));
            try {startActivity(browser);}
            catch(Exception e) {new AlertDialog.Builder(this).setMessage("Kein Browser verfügbar. developers.giphy.com im Browser öffnen.").setPositiveButton("OK",null).show();}
        });
        label("Bei GIPHY anmelden, eine API-App erstellen und den Schlüssel hier einfügen.",13);
        EditText key=new EditText(this);
        key.setHint("GIPHY API-Schlüssel (optional)");
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setSingleLine(true);layout.addView(key);
        action("GIF-Schlüssel speichern",() -> {
            getSharedPreferences("keyboard_settings",0).edit().putString("giphy_key",key.getText().toString().trim()).apply();
            key.setText("");new AlertDialog.Builder(this).setMessage("Schlüssel lokal gespeichert. Die GIF-Suche verwendet jetzt GIPHY.").setPositiveButton("OK",null).show();
        });
        action("GIPHY-Schlüssel entfernen (zurück zu ReactionGIFs)",() -> {
            getSharedPreferences("keyboard_settings",0).edit().remove("giphy_key").apply();
            new AlertDialog.Builder(this).setMessage("GIPHY-Schlüssel gelöscht. Ohne Schlüssel nutzt die Tastatur ReactionGIFs.").setPositiveButton("OK",null).show();
        });
        final String[] ratings={"g","pg","pg-13","r"};
        final String[] labels={"G: familienfreundlich","PG: milde Sprache", "PG-13: kräftige Sprache", "R: derber Humor und starke Sprache"};
        String storedRating=getSharedPreferences("keyboard_settings",0).getString("giphy_rating","r");
        int selectedRating=3;
        for(int i=0;i<ratings.length;i++)if(ratings[i].equals(storedRating))selectedRating=i;
        final int[] selected={selectedRating};
        Button ratingButton=new Button(this);
        ratingButton.setText("GIPHY-Filter: "+labels[selected[0]]);
        ratingButton.setAllCaps(false);
        ratingButton.setOnClickListener(v -> {
            selected[0]=(selected[0]+1)%ratings.length;
            getSharedPreferences("keyboard_settings",0).edit().putString("giphy_rating",ratings[selected[0]]).apply();
            ratingButton.setText("GIPHY-Filter: "+labels[selected[0]]);
        });
        layout.addView(ratingButton,new LinearLayout.LayoutParams(-1,-2));
        label("Eigene Daten löschen",19);
        action("Gelernte Wörter und Auswahlhistorie löschen",() -> new AlertDialog.Builder(this)
            .setTitle("Lernhistorie wirklich löschen?")
            .setMessage("Wörter, Wortfolgen und gelernte Auswahlen werden dauerhaft entfernt. Das eingebaute Wörterbuch bleibt erhalten.")
            .setNegativeButton("Abbrechen",null)
            .setPositiveButton("Löschen",(dialog,which) -> {
                AdaptiveKeyboardService.clearLearning(this);
                new AlertDialog.Builder(this).setMessage("Löschung angefordert. Lernhistorie wird im App-Speicher gelöscht.").setPositiveButton("OK",null).show();
            }).show());
        action("Gespeicherte Zwischenablage löschen",() -> new AlertDialog.Builder(this)
            .setTitle("Zwischenablage löschen?").setNegativeButton("Abbrechen",null)
            .setPositiveButton("Löschen",(dialog,which) -> new LearningDatabase(this).clearClipboard()).show());
        label("Datenschutz: Android kann den Inhalt von Tastatur-Eingaben an das ausgewählte IME übermitteln. Diese App speichert bestätigte Wort- und Satzzeichen-Tokens als lokale Häufigkeitsstatistiken sowie die letzten zwanzig kopierten Texte. Als vertraulich markierte Clips werden nicht in den Verlauf aufgenommen. Die gespeicherte Datei liegt in der privaten App-Datenbank; Android-Backups sind abgeschaltet.",13);
    }
    private void label(String value,int size) {
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);
        v.setPadding(0,dp(10),0,dp(9));layout.addView(v,new LinearLayout.LayoutParams(-1,-2));
    }
    private static final class CaretTestEditText extends EditText {
        private TextView readout;
        CaretTestEditText(Context context) {super(context);}
        void setReadout(TextView status) {readout=status;updateStatus();}
        @Override protected void onSelectionChanged(int start,int end) {
            super.onSelectionChanged(start,end);
            updateStatus();
        }
        private void updateStatus() {
            if(readout==null)return;
            int start=Math.max(0,getSelectionStart()),end=Math.max(0,getSelectionEnd());
            String caption=start==end?"Cursor: "+end+" / "+length():
                "Markierung: "+Math.min(start,end)+" – "+Math.max(start,end);
            readout.setText(caption);
        }
    }
    private void action(String title,Runnable action) {
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(5);layout.addView(b,p);
    }
}
