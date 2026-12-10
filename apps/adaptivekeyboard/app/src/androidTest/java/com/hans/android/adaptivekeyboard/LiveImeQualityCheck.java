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

/** Actual touchscreen selections in the app-owned isolated editor.
 * Explicit emulator-only test: the host selects/restores the test IME and
 * independently verifies the unchanged original learning database. */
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
        Candidate(String text,Rect bounds,int revision){this.text=text;this.bounds=bounds;this.revision=revision;}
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
    private static Candidate waitCenter(Instrumentation i,int editorId,int previousRevision){
        long end=SystemClock.elapsedRealtime()+20000;
        AtomicReference<String> diagnostic=new AtomicReference<>("not bound");
        Candidate previous=null;long stableSince=0;
        while(SystemClock.elapsedRealtime()<end){
            AtomicReference<Candidate> result=new AtomicReference<>();
            ui(i,()->{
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
                if(editor==null||editor.fieldId!=editorId||!i.getTargetContext().getPackageName().equals(editor.packageName)||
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
                result.set(new Candidate(value,new Rect(location[0],location[1],location[0]+center.getWidth(),location[1]+center.getHeight()),rev));
            });
            Candidate current=result.get();long now=SystemClock.elapsedRealtime();
            // Do not tap an intermediate render while delayed editor selection
            // callbacks are still invalidating its revision.
            if(current!=null&&previous!=null&&current.revision==previous.revision&&current.text.equals(previous.text)&&current.bounds.equals(previous.bounds)){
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
    static void run(Instrumentation i,StringBuilder report,String seed)throws Exception{
        if(seed==null||seed.length()>250||seed.trim().isEmpty())throw new AssertionError("Invalid isolated fixture");
        String fingerprint=android.os.Build.FINGERPRINT;
        if(!fingerprint.contains("generic")&&!fingerprint.contains("sdk_gphone"))throw new AssertionError("Emulator-only test");
        String expected=i.getTargetContext().getPackageName()+"/.AdaptiveKeyboardService";
        if(!expected.equals(Settings.Secure.getString(i.getTargetContext().getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD)))
            throw new AssertionError("Select test IME before running");
        UiAutomation auto=i.getUiAutomation();
        Intent intent=new Intent(i.getTargetContext(),SettingsActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity activity=i.startActivitySync(intent);EditText[] editor=new EditText[1];
        JSONArray steps=new JSONArray();
        try{
            i.waitForIdleSync();
            ui(i,()->{
                int id=activity.getResources().getIdentifier(FIELD,"id",activity.getPackageName());
                editor[0]=activity.findViewById(id);if(editor[0]==null)throw new AssertionError("Isolated editor unavailable");
                editor[0].setText(seed);editor[0].setSelection(seed.length());
                Button start=button(activity.getWindow().getDecorView());
                if(start==null||!start.performClick())throw new AssertionError("Trace start unavailable");
            });
            int editorId=editor[0].getId();
            int previousRevision=-1;
            SystemClock.sleep(400);
            for(int n=0;n<20;n++){
                String before=text(i,editor[0]);
                if(n==0&&!seed.equals(before))throw new AssertionError("Seed text changed before prediction");
                Candidate c=waitCenter(i,editorId,previousRevision);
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
                touch(auto,c.bounds);
                long end=SystemClock.elapsedRealtime()+5000;String after=before;
                while(after.equals(before)&&SystemClock.elapsedRealtime()<end){SystemClock.sleep(70);after=text(i,editor[0]);}
                if(after.equals(before)||!after.endsWith(c.text))throw new AssertionError("Actual selected token did not enter editor: "+c.text+" / "+after);
                if(!traced(c))throw new AssertionError("Missing matching trace for actual touch "+n);
                previousRevision=c.revision;
                steps.put(new JSONObject().put("revision",c.revision).put("position",4).put("before",before).put("selected",c.text).put("after",after));
                SystemClock.sleep(250); // new context revision and fresh lower row
            }
            waitCenter(i,editorId,previousRevision);
            PredictionTrace.stopAndReport();
            report.append("Actual twenty consecutive highest-ranked lower-row selections: ").append(text(i,editor[0])).append('\n');
            report.append("Steps: ").append(steps.toString()).append('\n');
            report.append("PASS: twenty real touchscreen selections, matching visible candidates, editor insertions and recorded trace taps.\n");
        }catch(Throwable failure){
            // Failure evidence is captured only from the isolated test activity.
            report.append("Completed verified selections: ").append(steps.toString()).append('\n');
            throw failure;
        }finally{ui(i,()->{PredictionTrace.clear();activity.finish();});}
    }
}
