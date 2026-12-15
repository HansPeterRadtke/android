package com.hans.android.adaptivekeyboard;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;
import android.graphics.Rect;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;

/** Actual repeated suggestion selections in the app-owned isolated editor.
 * Emulator uses touchscreen injection; explicitly authorized device tests
 * use guarded clicks on the actual suggestion view instead of screen-wide
 * injection. The host verifies the unchanged original learning database. */
final class LiveImeQualityCheck {
    private static final String FIELD="quality_test_editor";
    private static final String START="Testaufzeichnung starten";
    private static final String LLM=" (LLM)";
    private static final String PREFIX="Wortvorschlag: ";
    private LiveImeQualityCheck(){}
    private static final class Candidate {
        final String text;
        final Rect bounds;
        final int revision;
        final long firstSeenNs;
        Candidate(String text,Rect bounds,int revision,long firstSeenNs){
            this.text=text;this.bounds=bounds;this.revision=revision;this.firstSeenNs=firstSeenNs;
        }
    }
    private static void ui(Instrumentation i,Runnable r){
        AtomicReference<Throwable> fail=new AtomicReference<>();
        i.runOnMainSync(()->{try{r.run();}catch(Throwable t){fail.set(t);}});
        if(fail.get()!=null)throw new AssertionError("UI operation failed",fail.get());
    }
    private static Button button(View v){
        if(v instanceof Button&&START.contentEquals(((Button)v).getText()))return (Button)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++){
            Button b=button(g.getChildAt(n));if(b!=null)return b;
        }}return null;
    }
    private static String text(Instrumentation i,EditText field){
        AtomicReference<String> out=new AtomicReference<>();ui(i,()->out.set(field.getText().toString()));return out.get();
    }
    private static Object field(Class<?> type,Object instance,String name){
        try{Field f=type.getDeclaredField(name);f.setAccessible(true);return f.get(instance);}
        catch(ReflectiveOperationException e){throw new AssertionError("Test observation unavailable: "+name,e);}
    }
    private static boolean interactive(Activity a){
        return !a.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked() &&
            a.getSystemService(android.os.PowerManager.class).isInteractive() && !a.isFinishing();
    }
    private static Candidate waitCenter(Instrumentation i,Activity activity,EditText field,String before,int previousRevision,boolean guarded){
        int editorId=field.getId();
        long end=SystemClock.elapsedRealtime()+20000;
        AtomicReference<String> diagnostic=new AtomicReference<>("not bound");
        Candidate previous=null;long stableSince=0;
        while(SystemClock.elapsedRealtime()<end){
            AtomicReference<Candidate> result=new AtomicReference<>();
            ui(i,()->{
                if(guarded&&!interactive(activity))throw new AssertionError("Device no longer unlocked and interactive");
                Class<?> type=AdaptiveKeyboardService.class;
                AdaptiveKeyboardService service=(AdaptiveKeyboardService)field(type,null,"active");
                if(service==null)return;
                android.view.inputmethod.EditorInfo editor=service.getCurrentInputEditorInfo();
                int rev=(Integer)field(type,service,"predictionRevision");
                int rendered=(Integer)field(type,service,"lastCandidateRevision");
                TextView[] views=(TextView[])field(type,service,"suggestions");
                TextView center=views[4];
                Rect visible=new Rect();int[] location=new int[2];
                String value=center==null?"":center.getText().toString();
                String[] words=(String[])field(type,service,"visibleWords");
                boolean local=center!=null&&center.getLocalVisibleRect(visible);
                if(center!=null)center.getLocationOnScreen(location);
                diagnostic.set("inputViewShown="+service.isInputViewShown()+", expected="+editorId+", editor="+(editor==null?"none":editor.fieldId+"/"+editor.packageName)+", current="+rev+", rendered="+rendered+", previous="+previousRevision+", shown="+(center!=null&&center.isShown())+", attached="+(center!=null&&center.isAttachedToWindow())+", enabled="+(center!=null&&center.isEnabled())+", view="+value+", word="+words[4]+", desc="+(center==null?"":center.getContentDescription())+", location="+location[0]+","+location[1]+", size="+(center==null?"":center.getWidth()+"x"+center.getHeight())+", localVisible="+local+"/"+visible);
                var spacing=(SuggestionSpacing)field(type,service,"selectionSpacing");
                String predicted=(String)field(type,service,"lastSuggestionBefore");
                if(editor==null||editor.fieldId!=editorId||!i.getTargetContext().getPackageName().equals(editor.packageName)||
                    !field.hasFocus()||!before.contentEquals(field.getText())||
                    field.getSelectionStart()!=field.length()||field.getSelectionEnd()!=field.length()||
                    !nonLearning(service)||!predicted.equals(spacing.predictionText(before))||
                    !service.isInputViewShown()||rev==previousRevision||rendered!=rev||center==null||
                    !center.isAttachedToWindow()||!center.isShown()||!center.isEnabled())return;
                if(value.isEmpty()||!value.equals(words[4])||!(PREFIX+value+LLM).contentEquals(center.getContentDescription()))return;
                // Android's IME window can report a huge transformed local
                // visible rectangle. Use the actual display coordinates and
                // require the real touchscreen insertion and revision trace.
                android.graphics.Point screen=new android.graphics.Point();
                service.getDisplay().getRealSize(screen);
                int x=location[0]+center.getWidth()/2,y=location[1]+center.getHeight()/2;
                if(!local||center.getWidth()<=0||center.getHeight()<=0||x<0||y<0||x>=screen.x||y>=screen.y)return;
                result.set(new Candidate(value,new Rect(location[0],location[1],location[0]+center.getWidth(),location[1]+center.getHeight()),rev,SystemClock.elapsedRealtimeNanos()));
            });
            Candidate current=result.get();long now=SystemClock.elapsedRealtime();
            // Do not tap an intermediate render while delayed editor selection
            // callbacks are still invalidating its revision.
            if(current!=null&&previous!=null&&current.revision==previous.revision&&current.text.equals(previous.text)&&current.bounds.equals(previous.bounds)){
                current=new Candidate(current.text,current.bounds,current.revision,previous.firstSeenNs);
                if(now-stableSince>=300)return current;
            }else stableSince=now;
            previous=current;
            SystemClock.sleep(60);
        }
        throw new AssertionError("No fresh displayed center LLM suggestion: "+diagnostic.get());
    }
    /** Read the exact trace entry before the bounded trace can evict it. */
    private static boolean traced(Candidate candidate)throws Exception{
        synchronized(PredictionTrace.class){
            Deque<?> entries=(Deque<?>)field(PredictionTrace.class,null,"entries");
            for(Object entry:entries){
                if((Integer)field(entry.getClass(),entry,"revision")!=candidate.revision)continue;
                String tap=(String)field(entry.getClass(),entry,"tap");
                String prefix="\nTapped position 4: ";
                if(tap.startsWith(prefix)&&candidate.text.equals(new JSONArray("["+tap.substring(prefix.length())+"]").getString(0)))return true;
            }
            return false;
        }
    }
    private static void touch(UiAutomation auto,Rect r){
        long t=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent event=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,r.centerX(),r.centerY(),0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            try{if(!auto.injectInputEvent(event,true))throw new AssertionError("Touch injection rejected");}
            finally{event.recycle();}
            if(action==MotionEvent.ACTION_DOWN)SystemClock.sleep(25);
        }
    }
    private static boolean nonLearning(AdaptiveKeyboardService s){
        try {
            var method=AdaptiveKeyboardService.class.getDeclaredMethod("learnsMessageText");
            method.setAccessible(true);
            return Boolean.FALSE.equals(method.invoke(s));
        } catch(ReflectiveOperationException e){throw new AssertionError("Cannot verify non-learning mode",e);}
    }
    private static long guardedClick(Instrumentation i,Activity a,EditText editor,String before,Candidate c){
        AtomicReference<Long> started=new AtomicReference<>();
        ui(i,()->{
            Class<?> type=AdaptiveKeyboardService.class;
            var s=(AdaptiveKeyboardService)field(type,null,"active");
            var info=s==null?null:s.getCurrentInputEditorInfo();
            if(!interactive(a)||!editor.hasFocus()||!before.contentEquals(editor.getText())||
                editor.getSelectionStart()!=editor.length()||editor.getSelectionEnd()!=editor.length()||
                info==null||info.fieldId!=editor.getId()||
                !a.getPackageName().equals(info.packageName)||!s.isInputViewShown()||!nonLearning(s)||
                !Integer.valueOf(c.revision).equals(field(type,s,"predictionRevision"))||
                !Integer.valueOf(c.revision).equals(field(type,s,"lastCandidateRevision")))
                throw new AssertionError("Isolated editor or current revision changed before click");
            TextView[] views=(TextView[])field(type,s,"suggestions");
            TextView center=views[4];
            if(center==null||!center.isAttachedToWindow()||!center.isShown()||!center.isEnabled()||
                !c.text.contentEquals(center.getText())||!(PREFIX+c.text+LLM).contentEquals(center.getContentDescription()))
                throw new AssertionError("Suggestion view changed before click");
            String context=(String)field(type,s,"lastSuggestionBefore");
            var spacing=(SuggestionSpacing)field(type,s,"selectionSpacing");
            if(!context.equals(spacing.predictionText(before)))throw new AssertionError("Displayed context does not match editor");
            var policy=PunctuationSuggestions.forEditor(context);
            java.util.Set<String> seen=new java.util.HashSet<>();
            for(int n=0;n<views.length;n++){
                TextView v=views[n];String value=v.getText().toString();
                if(value.isEmpty()){
                    if(v.isEnabled())throw new AssertionError("Clickable empty slot");
                }else if(!v.isEnabled()||!(PREFIX+value+(n<3?" (Statistik)":LLM)).contentEquals(v.getContentDescription())||
                    !policy.allows(value)||!seen.add(TextContext.normalize(value)))
                    throw new AssertionError("Invalid prediction row slot "+n);
            }
            started.set(SystemClock.elapsedRealtimeNanos());
            if(!center.performClick())throw new AssertionError("Actual suggestion click failed");
        });
        return started.get();
    }
    static void run(Instrumentation i,StringBuilder report,String seed,boolean guarded)throws Exception{
        if(seed==null||seed.length()>250||seed.trim().isEmpty())throw new AssertionError("Invalid isolated fixture");
        String fingerprint=android.os.Build.FINGERPRINT;
        boolean emu=fingerprint.contains("generic")||fingerprint.contains("sdk_gphone");
        if(!emu&&!guarded)throw new AssertionError("Physical test requires explicit guarded mode");
        if(guarded&&(i.getTargetContext().getSystemService(android.app.KeyguardManager.class).isKeyguardLocked()||
            !i.getTargetContext().getSystemService(android.os.PowerManager.class).isInteractive()))
            throw new AssertionError("Device must be unlocked and interactive before starting");
        String expected=i.getTargetContext().getPackageName()+"/.AdaptiveKeyboardService";
        if(!expected.equals(Settings.Secure.getString(i.getTargetContext().getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD)))
            throw new AssertionError("Select test IME before running");
        UiAutomation auto=guarded?null:i.getUiAutomation();
        Intent intent=new Intent(i.getTargetContext(),SettingsActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity activity=i.startActivitySync(intent);EditText[] editor=new EditText[1];
        JSONArray steps=new JSONArray();
        java.util.List<Long> latencyMs=new java.util.ArrayList<>();
        try{
            i.waitForIdleSync();
            ui(i,()->{
                int id=activity.getResources().getIdentifier(FIELD,"id",activity.getPackageName());
                editor[0]=activity.findViewById(id);if(editor[0]==null)throw new AssertionError("Isolated editor unavailable");
                editor[0].setText(seed);editor[0].setSelection(seed.length());
                Button start=button(activity.getWindow().getDecorView());
                if(start==null||!start.performClick())throw new AssertionError("Trace start unavailable");
            });
            int previousRevision=-1;
            long previousAction=0;
            SystemClock.sleep(400);
            for(int n=0;n<20;n++){
                String before=text(i,editor[0]);
                if(n==0&&!seed.equals(before))throw new AssertionError("Seed text changed before prediction");
                Candidate c=waitCenter(i,activity,editor[0],before,previousRevision,guarded);
                if(previousAction>0)latencyMs.add(Math.max(0,(c.firstSeenNs-previousAction)/1_000_000L));
                if(n==0&&(seed.endsWith("\n")||seed.endsWith("\r"))){
                    String actualPrompt=null,completed=null;
                    synchronized(PredictionTrace.class){
                        Deque<?> entries=(Deque<?>)field(PredictionTrace.class,null,"entries");
                        for(Object entry:entries){
                            if((Integer)field(entry.getClass(),entry,"revision")!=c.revision)continue;
                            String detail=(String)field(entry.getClass(),entry,"detail");
                            for(String line:detail.split("\n")){
                                if(line.startsWith("Actual model input: "))actualPrompt=new JSONArray("["+line.substring("Actual model input: ".length())+"]").getString(0);
                                if(line.startsWith("Completed: "))completed=new JSONArray("["+line.substring("Completed: ".length())+"]").getString(0);
                            }
                        }
                    }
                    if(!seed.equals(completed)||actualPrompt==null||!actualPrompt.endsWith(seed))throw new AssertionError("Actual IME prompt lost line separator");
                    report.append("PASS: actual first IME prediction retains the exact line separator in its trace.\n");
                }
                if(guarded)previousAction=guardedClick(i,activity,editor[0],before,c);
                else {previousAction=SystemClock.elapsedRealtimeNanos();touch(auto,c.bounds);}
                long end=SystemClock.elapsedRealtime()+5000;String after=before;
                while(after.equals(before)&&SystemClock.elapsedRealtime()<end){SystemClock.sleep(70);after=text(i,editor[0]);}
                if(after.equals(before)||!after.endsWith(c.text)){
                    // Never replay a tap of uncertain effect. Record whether
                    // the exact selected revision reached the click handler
                    // and what the currently visible editor/row state is.
                    report.append("Failed touch diagnostic: selected revision=").append(c.revision)
                        .append(", traced=").append(traced(c)).append(", text unchanged=").append(after.equals(before))
                        .append(", bounds=").append(c.bounds).append('\n');
                    ui(i,()->{
                        var s=(AdaptiveKeyboardService)field(AdaptiveKeyboardService.class,null,"active");
                        if(s==null)return;
                        var type=AdaptiveKeyboardService.class;
                        report.append("After touch: revision=").append(field(type,s,"predictionRevision"))
                            .append(", rendered=").append(field(type,s,"lastCandidateRevision"))
                            .append(", context matches=").append(((String)field(type,s,"lastSuggestionBefore"))
                                .equals(((SuggestionSpacing)field(type,s,"selectionSpacing")).predictionText(editor[0].getText().toString())))
                            .append(", focused=").append(editor[0].hasFocus())
                            .append(", caret=").append(editor[0].getSelectionStart()).append('/').append(editor[0].getSelectionEnd())
                            .append(", shown=").append(s.isInputViewShown()).append('\n');
                    });
                    throw new AssertionError("Actual selected token did not enter editor: "+c.text+" / "+after);
                }
                if(!traced(c))throw new AssertionError("Missing matching trace for actual touch "+n);
                previousRevision=c.revision;
                steps.put(new JSONObject().put("revision",c.revision).put("position",4).put("before",before).put("selected",c.text).put("after",after));
                // No artificial post-tap wait: poll for the next current result.
            }
            Candidate last=waitCenter(i,activity,editor[0],text(i,editor[0]),previousRevision,guarded);
            latencyMs.add(Math.max(0,(last.firstSeenNs-previousAction)/1_000_000L));
            if(latencyMs.size()!=20)throw new AssertionError("Incomplete latency observations");
            PredictionTrace.stopAndReport();
            report.append("Tap to first observation of subsequently stable lower center (ms; includes polling overhead): ").append(latencyMs).append('\n');
            report.append("Latest revision-to-display numeric diagnostics (no editor text):\n").append(PredictionTimings.debugReport()).append('\n');
            report.append("Actual twenty consecutive highest-ranked lower-row selections: ").append(text(i,editor[0])).append('\n');
            report.append("Steps: ").append(steps.toString()).append('\n');
            report.append(guarded?"PASS: twenty guarded actual view selections":"PASS: twenty real touchscreen selections")
                .append(", matching visible candidates, editor insertions and recorded trace taps.\n");
        }catch(Throwable failure){
            // Failure evidence is captured only from the isolated test activity.
            report.append("Completed verified selections: ").append(steps.toString()).append('\n');
            throw failure;
        }finally{ui(i,()->{PredictionTrace.clear();activity.finish();});}
    }
}
