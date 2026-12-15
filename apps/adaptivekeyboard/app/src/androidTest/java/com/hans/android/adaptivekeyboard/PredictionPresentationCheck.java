package com.hans.android.adaptivekeyboard;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

/** Live views and inference, confined to the app's non-learning editor.
 * Physical execution requires a separate explicit opt-in and an already
 * selected IME. No ordinary messages, clipboard actions or history edits. */
final class PredictionPresentationCheck {
    private static void ui(Instrumentation i,Runnable r){
        AtomicReference<Throwable> fail=new AtomicReference<>();
        i.runOnMainSync(()->{try{r.run();}catch(Throwable t){fail.set(t);}});
        if(fail.get()!=null)throw new AssertionError("UI operation failed",fail.get());
    }
    private static Object field(Object o,String n){
        try{Field f=AdaptiveKeyboardService.class.getDeclaredField(n);f.setAccessible(true);return f.get(o);}
        catch(Exception e){throw new AssertionError(n,e);}
    }
    private static Object call(Object o,String n){
        try{Method m=AdaptiveKeyboardService.class.getDeclaredMethod(n);m.setAccessible(true);return m.invoke(o);}
        catch(Exception e){throw new AssertionError(n,e);}
    }
    private static AdaptiveKeyboardService service(){return (AdaptiveKeyboardService)field(null,"active");}
    private static boolean bound(Context c,EditText e,AdaptiveKeyboardService s){
        if(s==null||!s.isInputViewShown()||s.getCurrentInputEditorInfo()==null)return false;
        var info=s.getCurrentInputEditorInfo();
        return c.getPackageName().equals(info.packageName)&&info.fieldId==e.getId()&&
            Boolean.TRUE.equals(call(s,"isolatedQualityField"))&&
            Boolean.FALSE.equals(call(s,"learnsMessageText"))&&Boolean.TRUE.equals(field(s,"initialHistoryReady"));
    }
    private static boolean containsText(View v,String text){
        if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return true;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++)
            if(containsText(g.getChildAt(n),text))return true;}
        return false;
    }
    private static void toolbar(AdaptiveKeyboardService s){
        View toolbar=(View)field(s,"toolbar");
        for(String text:List.of("GIF","☻","📋"))
            if(!containsText(toolbar,text))throw new AssertionError("Missing dedicated tool: "+text);
    }
    private static List<String> rows(AdaptiveKeyboardService s,String before,int first,int end){
        TextView[] views=(TextView[])field(s,"suggestions");
        String[] words=(String[])field(s,"visibleWords");
        var policy=PunctuationSuggestions.forEditor(before);
        List<String> shown=new ArrayList<>();
        for(int n=first;n<end;n++){
            TextView v=views[n];String text=v.getText().toString();
            if(text.isEmpty()){
                if(v.isEnabled()||!words[n].isEmpty())throw new AssertionError("Clickable empty slot "+n);
            }else{
                String wanted="Wortvorschlag: "+text+(n<3?" (Statistik)":" (LLM)");
                if(!v.isEnabled()||!text.equals(words[n])||!wanted.contentEquals(v.getContentDescription())||
                    !policy.allows(text)||(!PersonalNextWords.valid(text)&&!TokenHistory.isSymbol(text)))
                    throw new AssertionError("Invalid prediction slot "+n+": "+text+" / "+v.getContentDescription());
                shown.add(text);
            }
        }
        toolbar(s);
        return shown;
    }
    private static void blank(AdaptiveKeyboardService s,String before,int first,int end){
        if(!rows(s,before,first,end).isEmpty())throw new AssertionError("Pending slots were not blank");
    }
    private static List<String> awaitRow(Instrumentation i,Context c,EditText e,String before,
                                          int first,int end,long timeout)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+timeout;
        while(SystemClock.elapsedRealtime()<deadline){
            AtomicReference<List<String>> ready=new AtomicReference<>();
            ui(i,()->{
                AdaptiveKeyboardService s=service();
                if(!bound(c,e,s)||!before.contentEquals(e.getText())||
                    !before.equals(field(s,"lastSuggestionBefore"))||
                    !Objects.equals(field(s,"predictionRevision"),field(s,"lastCandidateRevision")))return;
                var shown=rows(s,before,first,end);
                if(first==0||!shown.isEmpty())ready.set(shown);
            });
            if(ready.get()!=null)return ready.get();
            SystemClock.sleep(35);
        }
        throw new AssertionError("No current "+(first==0?"statistical":"neural")+" row for "+before);
    }
    static void run(Instrumentation i,StringBuilder report,boolean physical)throws Exception{
        Context c=i.getTargetContext();
        boolean emu=android.os.Build.FINGERPRINT.contains("generic")||android.os.Build.FINGERPRINT.contains("sdk_gphone");
        if(!emu&&!physical)throw new AssertionError("Physical test requires isolated-test authorization");
        String ime=c.getPackageName()+"/.AdaptiveKeyboardService";
        if(emu){
            for(String command:new String[]{"ime enable "+ime,"ime set "+ime}){
                try(android.os.ParcelFileDescriptor fd=i.getUiAutomation().executeShellCommand(command);
                    java.io.InputStream in=new java.io.FileInputStream(fd.getFileDescriptor())){in.readAllBytes();}
            }
            c.getSharedPreferences("keyboard_settings",0).edit().putBoolean("incognito",false)
                .putBoolean("neural_predictions",true).commit();
        }
        if(!ime.equals(Settings.Secure.getString(c.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD)))
            throw new AssertionError("Test requires selected keyboard");
        var prefs=c.getSharedPreferences("keyboard_settings",0);
        if(prefs.getBoolean("incognito",false)||!prefs.getBoolean("neural_predictions",true))
            throw new AssertionError("Test requires ordinary prediction mode; existing preferences unchanged");
        Activity a=i.startActivitySync(new Intent(c,SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        EditText[] editor=new EditText[1];
        try{
            ui(i,()->{
                int id=a.getResources().getIdentifier("quality_test_editor","id",a.getPackageName());
                editor[0]=a.findViewById(id);
                if(editor[0]==null)throw new AssertionError("Missing non-learning test editor");
                editor[0].setText("Please check the file,");
                editor[0].setSelection(editor[0].length());
                editor[0].requestFocus();
                InputMethodManager imm=(InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE);
                imm.restartInput(editor[0]);imm.showSoftInput(editor[0],InputMethodManager.SHOW_IMPLICIT);
            });
            EditText e=editor[0];
            long ready=SystemClock.elapsedRealtime()+45000;
            boolean found=false;
            while(SystemClock.elapsedRealtime()<ready){
                AtomicReference<Boolean> b=new AtomicReference<>(false);
                ui(i,()->b.set(bound(c,e,service())));
                if(b.get()){found=true;break;}
                SystemClock.sleep(100);
            }
            if(!found)throw new AssertionError("Non-learning test editor did not bind");
            // Inject adversarial *in-memory* history only in the disposable
            // emulator. The phone must use its real existing learning state.
            if(emu)ui(i,()->{
                TokenHistory h=(TokenHistory)field(service(),"tokenHistory");
                for(int n=0;n<30;n++){h.learn("file",",");h.learn(",",",");h.learn(",",",,");}
                for(int n=0;n<100;n++){h.learn(",","987654321");h.learn(",","unrelatedfixture");}
                PredictionModel p=(PredictionModel)field(service(),"predictions");
                for(int n=0;n<30;n++){
                    p.learnTyped("please","file","the");
                    p.learnTyped("weil","stimmt","Das");
                }
            });
            for(String seed:List.of("Please check the file,","Please check the file, ","Das stimmt,","Das stimmt, ")){
                AtomicReference<ExecutorService> worker=new AtomicReference<>();
                ui(i,()->{
                    if(!bound(c,e,service()))throw new AssertionError("Wrong focused editor");
                    worker.set((ExecutorService)field(service(),"neuralWorker"));
                });
                CountDownLatch running=new CountDownLatch(1),release=new CountDownLatch(1);
                AtomicReference<java.util.concurrent.RejectedExecutionHandler> originalPolicy=new AtomicReference<>();
                AtomicReference<Runnable> gateTask=new AtomicReference<>();
                ui(i,()->{
                    var s=service();
                    call(s,"clearPredictionRows");
                    android.os.Handler handler=(android.os.Handler)field(s,"handler");
                    for(String name:List.of("scheduledSnapshot","scheduledNeural")){
                        Runnable pending=(Runnable)field(s,name);
                        if(pending!=null)handler.removeCallbacks(pending);
                    }
                    java.util.concurrent.ThreadPoolExecutor executor=(java.util.concurrent.ThreadPoolExecutor)worker.get();
                    executor.getQueue().clear();
                    // A late editor callback can enqueue a prediction while
                    // the test gate is waiting behind existing inference.
                    // Protect just the queued gate against DiscardOldestPolicy.
                    // Restore the production policy before testing the new
                    // editor revision, including the actual queued inference.
                    var previous=executor.getRejectedExecutionHandler();
                    originalPolicy.set(previous);
                    Runnable gate=()->{
                        executor.setRejectedExecutionHandler(previous);
                        running.countDown();
                        try{release.await(30,TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}
                    };
                    gateTask.set(gate);
                    executor.setRejectedExecutionHandler((task,pool)->{
                        if(!pool.getQueue().contains(gate))previous.rejectedExecution(task,pool);
                    });
                    executor.execute(gate);
                });
                List<String> upper;
                try{
                    if(!running.await(15,TimeUnit.SECONDS))throw new AssertionError("Neural test gate unavailable");
                    ui(i,()->{
                        AdaptiveKeyboardService s=service();
                        if(!bound(c,e,s))throw new AssertionError("Wrong focused editor");
                        e.setText(seed);e.setSelection(e.length());
                        call(s,"refreshSuggestions");
                        blank(s,seed,0,6); // actual pending state, not a screenshot assumption
                    });
                    upper=awaitRow(i,c,e,seed,0,3,10000);
                    if(emu){
                        if(upper.contains("987654321")||upper.contains("unrelatedfixture"))
                            throw new AssertionError("Unrelated global comma history in upper row: "+upper);
                        String expected=seed.startsWith("Please")?"please":"weil";
                        if(!upper.stream().anyMatch(expected::equalsIgnoreCase))
                            throw new AssertionError("Missing contextual personal candidate: "+upper);
                    }
                    ui(i,()->{
                        AdaptiveKeyboardService s=service();
                        if(!bound(c,e,s))throw new AssertionError("Wrong editor during neural wait");
                        blank(s,seed,3,6); // model worker deliberately still held
                    });
                }finally{
                    release.countDown();
                    var executor=(java.util.concurrent.ThreadPoolExecutor)worker.get();
                    if(originalPolicy.get()!=null)executor.setRejectedExecutionHandler(originalPolicy.get());
                    if(gateTask.get()!=null)executor.remove(gateTask.get());
                }
                long start=SystemClock.elapsedRealtime();
                List<String> lower=awaitRow(i,c,e,seed,3,6,15000);
                long elapsed=SystemClock.elapsedRealtime()-start;
                ui(i,()->{
                    var s=service();
                    if(!bound(c,e,s)||!upper.equals(rows(s,seed,0,3)))
                        throw new AssertionError("Neural result changed the statistical row");
                });
                report.append(seed).append(" upper=").append(upper).append(" lower=").append(lower)
                    .append(" lower wait after gate release=").append(elapsed).append(" ms\n");
                // An actual visible lexical suggestion must insert into the
                // isolated editor. Never tap or send in any other editor.
                AtomicReference<String> selected=new AtomicReference<>();
                ui(i,()->{
                    var s=service();
                    if(!bound(c,e,s)||!seed.equals(field(s,"lastSuggestionBefore"))||
                        !Objects.equals(field(s,"predictionRevision"),field(s,"lastCandidateRevision")))
                        throw new AssertionError("Stale selection");
                    TextView[] views=(TextView[])field(s,"suggestions");
                    for(int n=3;n<6;n++){
                        String v=views[n].getText().toString();
                        if(views[n].isEnabled()&&PersonalNextWords.valid(v)){
                            selected.set(v);views[n].performClick();break;
                        }
                    }
                });
                if(selected.get()==null)throw new AssertionError("No lexical lower candidate");
                String expected=seed+(seed.endsWith(" ")?"":" ")+selected.get();
                long end=SystemClock.elapsedRealtime()+5000;boolean inserted=false;
                while(SystemClock.elapsedRealtime()<end){
                    AtomicReference<String> after=new AtomicReference<>();
                    ui(i,()->after.set(e.getText().toString()));
                    if(expected.equals(after.get())){inserted=true;break;}
                    SystemClock.sleep(30);
                }
                if(!inserted)throw new AssertionError("Actual candidate insertion failed: "+expected);
            }
            if(emu){
                String seed="Please check the fixtureterm ";
                ui(i,()->{
                    var s=service();
                    if(!bound(c,e,s))throw new AssertionError("Wrong focused editor");
                    TokenHistory h=(TokenHistory)field(s,"tokenHistory");
                    for(String word:List.of("one","two","three","four","five","six","seven"))
                        h.restore("fixtureterm",word,100);
                    h.restore("fixtureterm",",",8);
                    PredictionModel p=(PredictionModel)field(s,"predictions");
                    for(int n=0;n<30;n++)p.learnTyped("please","fixtureterm","the");
                    e.setText(seed);e.setSelection(e.length());
                    call(s,"refreshSuggestions");
                });
                var upper=awaitRow(i,c,e,seed,0,3,10000);
                if(!upper.contains(",")||!upper.stream().anyMatch("please"::equalsIgnoreCase))
                    throw new AssertionError("Observed comma disappeared behind frequent word transitions: "+upper);
                report.append("Observed mark retained with seven higher-count lexical transitions: ").append(upper).append('\n');
            }
            report.append("PASS: actual pending rows blank/disabled, toolbar separate, four comma contexts in both rows and four real candidate insertions.\n");
        }finally{ui(i,()->a.finish());}
    }
}
