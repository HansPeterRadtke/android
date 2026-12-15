package com.hans.android.adaptivekeyboard;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Real IME editor commits and callbacks, actual database, actual displayed
 * middle slot and clipboard panel. Run only on an isolated QA emulator;
 * the host must preserve/restore its original application data and IME. */
final class ConfirmedInputCheck {
    private static void ui(Instrumentation i,Runnable r){
        AtomicReference<Throwable> fail=new AtomicReference<>();
        i.runOnMainSync(()->{try{r.run();}catch(Throwable t){fail.set(t);}});
        if(fail.get()!=null)throw new AssertionError("UI operation failed",fail.get());
    }
    private static Object field(Object o,String name){
        try{Field f=AdaptiveKeyboardService.class.getDeclaredField(name);f.setAccessible(true);return f.get(o);}
        catch(Exception e){throw new AssertionError(name,e);}
    }
    private static void call(AdaptiveKeyboardService s,String name,Class<?> type,Object argument){
        try{Method m=AdaptiveKeyboardService.class.getDeclaredMethod(name,type);m.setAccessible(true);m.invoke(s,argument);}
        catch(Exception e){throw new AssertionError(name,e);}
    }
    private static AdaptiveKeyboardService service(){return (AdaptiveKeyboardService)field(null,"active");}
    private static EditText findEditor(View v){
        if(v instanceof EditText&&"Ich wollte heute …".contentEquals(((EditText)v).getHint()))return (EditText)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++){EditText found=findEditor(g.getChildAt(n));if(found!=null)return found;}}
        return null;
    }
    private static TextView findText(View v,String value){
        if(v instanceof TextView&&value.contentEquals(((TextView)v).getText()))return (TextView)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++){TextView found=findText(g.getChildAt(n),value);if(found!=null)return found;}}
        return null;
    }
    private static String text(Instrumentation i,EditText e){
        AtomicReference<String> v=new AtomicReference<>();ui(i,()->v.set(e.getText().toString()));return v.get();
    }
    private static void untilText(Instrumentation i,EditText e,String wanted)throws Exception{
        long end=SystemClock.elapsedRealtime()+8000;
        while(SystemClock.elapsedRealtime()<end){if(text(i,e).equals(wanted))return;SystemClock.sleep(30);}
        throw new AssertionError("Expected text "+wanted+"; found "+text(i,e));
    }
    private static void type(Instrumentation i,EditText e,String value)throws Exception{
        String expected=text(i,e);
        android.util.Log.i("ConfirmedUsesQA","Typing "+value+" after length="+expected.length());
        for(int p=0;p<value.length();p++){
            String ch=value.substring(p,p+1);
            ui(i,()->{var service=service();if(service==null||service.getCurrentInputConnection()==null)throw new AssertionError("Editor connection missing before key "+ch);call(service,"enterCharacter",String.class,ch);});
            expected+=ch;
            untilText(i,e,expected);
        }
    }
    private static void action(Instrumentation i,String name,Class<?> type,Object arg){
        ui(i,()->call(service(),name,type,arg));
    }
    private static long scalar(LearningDatabase db,String sql,String...args)throws Exception{
        try(Cursor c=db.getReadableDatabase().rawQuery(sql,args)){return c.moveToFirst()?c.getLong(0):0;}
    }
    private static void drained(LearningDatabase db)throws Exception{
        CountDownLatch latch=new CountDownLatch(1);db.readLearningStats(stats->latch.countDown());
        if(!latch.await(10,TimeUnit.SECONDS))throw new AssertionError("DB queue");
    }
    private static void count(LearningDatabase db,String word,int expected,int selected)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+2500;
        long actual=0,choice=0;
        do{
            drained(db);actual=scalar(db,"SELECT typed FROM words WHERE token=?",word);
            choice=scalar(db,"SELECT selected FROM words WHERE token=?",word);
            if(actual==expected&&choice==selected)return;
            if(actual>expected||choice>selected)break;
            SystemClock.sleep(50);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError(word+" expected "+expected+"/"+selected+" actual "+actual+"/"+choice);
    }
    private static void center(Instrumentation i,String expected,boolean tap)throws Exception{
        long end=SystemClock.elapsedRealtime()+10000;
        while(SystemClock.elapsedRealtime()<end){
            AtomicReference<Boolean> ok=new AtomicReference<>(false);
            ui(i,()->{
                AdaptiveKeyboardService s=service();if(s==null)return;
                String[] words=(String[])field(s,"visibleWords");TextView[] views=(TextView[])field(s,"suggestions");
                if(!field(s,"predictionRevision").equals(field(s,"lastCandidateRevision")))return;
                if(expected.equalsIgnoreCase(words[1])&&views[1]!=null&&expected.equalsIgnoreCase(views[1].getText().toString())){
                    ok.set(true);if(tap)views[1].performClick();
                }
            });
            if(ok.get())return;SystemClock.sleep(60);
        }
        AtomicReference<String> diag=new AtomicReference<>();ui(i,()->diag.set(java.util.Arrays.toString((String[])field(service(),"visibleWords"))));
        throw new AssertionError("Center expected "+expected+" actual "+diag.get());
    }
    private static List<String> clips(LearningDatabase db)throws Exception{
        AtomicReference<List<String>> r=new AtomicReference<>();CountDownLatch l=new CountDownLatch(1);
        db.readClipboard(v->{r.set(v);l.countDown();});if(!l.await(10,TimeUnit.SECONDS))throw new AssertionError("Clipboard read");
        return r.get();
    }
    private static void clipRow(Instrumentation i,String value,boolean hold)throws Exception{
        long end=SystemClock.elapsedRealtime()+8000;
        while(SystemClock.elapsedRealtime()<end){
            AtomicReference<Boolean> found=new AtomicReference<>(false);
            ui(i,()->{
                View panel=(View)field(service(),"panel");TextView row=findText(panel,value);
                if(row!=null){found.set(true);if(hold){if(!row.performLongClick())throw new AssertionError("No long press");}else row.performClick();}
            });
            if(found.get())return;SystemClock.sleep(60);
        }
        throw new AssertionError("Clipboard row unavailable");
    }
    private static TextView findVisibleText(View view,String label){
        if(view.getVisibility()!=View.VISIBLE)return null;
        if(view instanceof TextView&&label.contentEquals(((TextView)view).getText()))return (TextView)view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int n=0;n<group.getChildCount();n++){
                TextView found=findVisibleText(group.getChildAt(n),label);
                if(found!=null)return found;
            }
        }
        return null;
    }
    private static void menu(Instrumentation i,String label)throws Exception{
        long end=SystemClock.elapsedRealtime()+5000;
        while(SystemClock.elapsedRealtime()<end){
            AtomicReference<Boolean> done=new AtomicReference<>(false);
            ui(i,()->{
                TextView item=findVisibleText((View)field(service(),"panel"),label);
                if(item!=null&&item.isEnabled()){item.performClick();done.set(true);}
            });
            if(done.get())return;
            SystemClock.sleep(80);
        }
        throw new AssertionError("Clipboard action unavailable: "+label);
    }
    private static void waitClips(LearningDatabase db,List<String> expected)throws Exception{
        long end=SystemClock.elapsedRealtime()+4000;
        List<String> actual;
        do{
            actual=clips(db);
            if(expected.equals(actual))return;
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("Clipboard order mismatch: "+actual+" expected "+expected);
    }
    private static void verifyEditorReads(Instrumentation i){
        ui(i,()->{
            class Probe extends android.view.inputmethod.BaseInputConnection {
                int surrounding,legacy; boolean fallback;
                Probe(){super(new View(i.getTargetContext()),true);}
                @Override public android.view.inputmethod.SurroundingText getSurroundingText(int b,int a,int flags){
                    surrounding++;
                    return fallback?null:new android.view.inputmethod.SurroundingText("before chosen after",7,13,0);
                }
                @Override public CharSequence getTextBeforeCursor(int n,int f){legacy++;return "before ";}
                @Override public CharSequence getTextAfterCursor(int n,int f){legacy++;return " after";}
                @Override public CharSequence getSelectedText(int f){legacy++;return "chosen";}
            }
            Probe probe=new Probe();
            var snapshot=AdaptiveKeyboardService.captureEditor(probe,4096,24);
            if(!snapshot.hasSurroundingText||!snapshot.selection||!snapshot.before.equals("before ")||
                    !snapshot.after.equals(" after")||snapshot.readCalls!=1||probe.surrounding!=1||probe.legacy!=0)
                throw new AssertionError("Native surrounding text must require exactly one read");
            probe.fallback=true;
            snapshot=AdaptiveKeyboardService.captureEditor(probe,4096,24);
            if(!snapshot.hasSurroundingText||!snapshot.selection||!snapshot.before.equals("before ")||
                    !snapshot.after.equals(" after")||snapshot.readCalls!=4||probe.surrounding!=2||probe.legacy!=3)
                throw new AssertionError("Legacy surrounding fallback must run only once");
        });
    }
    static void run(Instrumentation i,StringBuilder report)throws Exception{
        Context c=i.getTargetContext();String id=c.getPackageName()+"/.AdaptiveKeyboardService";
        if(android.os.Build.VERSION.SDK_INT>=31)verifyEditorReads(i);
        if(!android.os.Build.FINGERPRINT.contains("generic")&&!android.os.Build.FINGERPRINT.contains("sdk_gphone"))throw new AssertionError("Emulator only");
        // Select the test IME only after instrumentation has started in the
        // target process. Starting it first can leave the service in a
        // separate pre-instrumentation process on this QA device.
        for(String command:new String[]{"ime enable "+id,"ime set "+id}){
            try(android.os.ParcelFileDescriptor fd=i.getUiAutomation().executeShellCommand(command);
                java.io.InputStream in=new java.io.FileInputStream(fd.getFileDescriptor())){
                in.readAllBytes();
            }
        }
        if(!id.equals(Settings.Secure.getString(c.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD)))throw new AssertionError("Select test IME");
        c.getSharedPreferences("keyboard_settings",0).edit().putBoolean("incognito",false).putBoolean("neural_predictions",false).commit();
        Intent intent=new Intent(c,SettingsActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity a=i.startActivitySync(intent);EditText[] editor=new EditText[1];int[] sends={0};
        ClipboardManager cb=(ClipboardManager)c.getSystemService(Context.CLIPBOARD_SERVICE);ClipData[] original=new ClipData[1];
        try{
            ui(i,()->{
                original[0]=cb.getPrimaryClip();
                editor[0]=findEditor(a.getWindow().getDecorView());if(editor[0]==null)throw new AssertionError("Ordinary editor missing");
                editor[0].setText("");
                editor[0].setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                editor[0].setImeOptions(EditorInfo.IME_ACTION_SEND);
                editor[0].setOnEditorActionListener((v,action,event)->{
                    if(action==EditorInfo.IME_ACTION_SEND){sends[0]++;editor[0].setText("");return true;}return false;
                });
                editor[0].requestFocus();
                InputMethodManager imm=(InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE);
                imm.restartInput(editor[0]);imm.showSoftInput(editor[0],InputMethodManager.SHOW_IMPLICIT);
            });
            EditText e=editor[0];long end=SystemClock.elapsedRealtime()+30000;
            boolean readyForInput=false;
            while(SystemClock.elapsedRealtime()<end){
                AtomicReference<Boolean> ready=new AtomicReference<>(false);
                ui(i,()->{var s=service();ready.set(s!=null&&s.isInputViewShown()&&Boolean.TRUE.equals(field(s,"initialHistoryReady"))&&s.getCurrentInputEditorInfo()!=null&&(s.getCurrentInputEditorInfo().imeOptions&EditorInfo.IME_MASK_ACTION)==EditorInfo.IME_ACTION_SEND);});
                if(ready.get()){readyForInput=true;break;}SystemClock.sleep(100);
            }
            if(!readyForInput)throw new AssertionError("IME not bound in the instrumented target process, active="+(service()!=null));
            LearningDatabase db=(LearningDatabase)field(service(),"database");
            for(int j=0;j<4;j++){
                type(i,e,"qazmeka vobitena tramudo");
                final int attempt=j;
                ui(i,()->{
                    var s=service();TypedWordDraft d=(TypedWordDraft)field(s,"draft");
                    EditorInsertionReceipt receipt=(EditorInsertionReceipt)field(s,"inputReceipt");
                    android.util.Log.i("ConfirmedUsesQA","Before send "+attempt+" draft="+d.beforeText()+" has="+d.hasInput()+" receipt="+receipt.left()+" pending="+field(s,"pendingLocalWord")+" pendingTail="+field(s,"pendingLocalTail"));
                });
                if(j%2==0)action(i,"enterDelimiter",String.class,"\n");
                else ui(i,()->e.setText("")); // application's Send/clear
                untilText(i,e,"");SystemClock.sleep(180);
                count(db,"qazmeka",j+1,0);count(db,"vobitena",j+1,0);count(db,"tramudo",j+1,0);
            }
            android.util.Log.i("ConfirmedUsesQA","PASS four repeated sends with exact durable counts");
            if(sends[0]!=2)throw new AssertionError("Explicit Send not delivered exactly twice: "+sends[0]);
            type(i,e,"qazmeka vobitena ");
            center(i,"tramudo",true);
            untilText(i,e,"qazmeka vobitena tramudo");
            action(i,"enterDelimiter",String.class,"\n");untilText(i,e,"");
            count(db,"qazmeka",5,0);count(db,"vobitena",5,0);count(db,"tramudo",5,1);
            if(scalar(db,"SELECT cnt FROM triples WHERE prev2=? AND prev=? AND word=?","qazmeka","vobitena","tramudo")!=5)
                throw new AssertionError("Wrong exact triple after typed/selected Send");
            android.util.Log.i("ConfirmedUsesQA","PASS selected word and exact triple");
            // A later less frequent alternative cannot steal the middle slot.
            type(i,e,"qazmeka vobitena zortima");action(i,"enterDelimiter",String.class,"\n");untilText(i,e,"");
            count(db,"zortima",1,0);SystemClock.sleep(300);
            type(i,e,"qazmeka vobitena ");center(i,"tramudo",false);
            ui(i,()->e.setText(""));untilText(i,e,"");SystemClock.sleep(300);
            android.util.Log.i("ConfirmedUsesQA","PASS stable center rank");
            // A pause while typing must not permanently count a partial spelling.
            type(i,e,"slofix");SystemClock.sleep(600);
            type(i,e,"word");action(i,"enterDelimiter",String.class,"\n");untilText(i,e,"");
            count(db,"slofix",0,0);count(db,"slofixword",1,0);
            android.util.Log.i("ConfirmedUsesQA","PASS paused typing replacement");
            // Capture three unique clipboard entries, without counting copies.
            String[] values={"pazdora miklena pazdora","clixmoba","clixnoba"};
            for(String value:values){
                ui(i,()->cb.setPrimaryClip(ClipData.newPlainText("fixture",value)));
                SystemClock.sleep(200);
                ui(i,()->{try{Method m=AdaptiveKeyboardService.class.getDeclaredMethod("captureClipboard");m.setAccessible(true);m.invoke(service());}catch(Exception ex){throw new AssertionError(ex);}});
            }
            count(db,"pazdora",0,0);count(db,"miklena",0,0);
            action(i,"showMode",String.class,"clipboard");
            clipRow(i,values[0],false);untilText(i,e,values[0]);
            count(db,"pazdora",2,0);count(db,"miklena",1,0);
            if(!"clipboard".equals(field(service(),"mode")))throw new AssertionError("Clipboard closed after paste");
            ui(i,()->e.setText(""));untilText(i,e,"");SystemClock.sleep(180);
            count(db,"pazdora",2,0);
            // Real long-press action and persisted ordering.
            List<String> old=clips(db);int from=old.indexOf(values[1]);
            if(from<=0)throw new AssertionError("Unexpected clipboard order");
            clipRow(i,values[1],true);menu(i,"Nach oben");SystemClock.sleep(250);
            List<String> up=new ArrayList<>(old);java.util.Collections.swap(up,from,from-1);waitClips(db,up);
            clipRow(i,values[1],true);menu(i,"Nach unten");SystemClock.sleep(250);
            waitClips(db,old);
            clipRow(i,values[2],true);
            // An asynchronous list refresh must not close the selected clip's
            // open action menu. Wait for the replacement view, not a sleep.
            AtomicReference<View> originalPanelChild=new AtomicReference<>();
            ui(i,()->{
                ViewGroup panel=(ViewGroup)field(service(),"panel");
                originalPanelChild.set(panel.getChildAt(0));
                try{
                    Method m=AdaptiveKeyboardService.class.getDeclaredMethod("showClipboardPanel");
                    m.setAccessible(true);m.invoke(service());
                }catch(Exception ex){throw new AssertionError(ex);}
            });
            long refreshEnd=SystemClock.elapsedRealtime()+5000;
            boolean refreshed=false;
            while(SystemClock.elapsedRealtime()<refreshEnd){
                AtomicReference<Boolean> changed=new AtomicReference<>(false);
                ui(i,()->{ViewGroup panel=(ViewGroup)field(service(),"panel");
                    changed.set(panel.getChildAt(0)!=originalPanelChild.get());});
                if(changed.get()){refreshed=true;break;}
                SystemClock.sleep(40);
            }
            if(!refreshed)throw new AssertionError("Clipboard refresh did not replace list");
            menu(i,"Löschen");SystemClock.sleep(250);
            List<String> remaining=new ArrayList<>(old);remaining.remove(values[2]);waitClips(db,remaining);
            android.util.Log.i("ConfirmedUsesQA","PASS clipboard exact counts and delete/reorder");
            // Re-rendering must not resurrect the still-current clipboard.
            action(i,"showMode",String.class,"letters");action(i,"showMode",String.class,"clipboard");
            SystemClock.sleep(250);if(clips(db).contains(values[2]))throw new AssertionError("Deleted current clip resurrected");
            action(i,"showMode",String.class,"letters");
            // Android editor's own context-menu Paste (not keyboard panel).
            ui(i,()->e.setText(""));SystemClock.sleep(300);
            ui(i,()->{cb.setPrimaryClip(ClipData.newPlainText("fixture","xenopa rupena"));e.onTextContextMenuItem(android.R.id.paste);});
            untilText(i,e,"xenopa rupena");SystemClock.sleep(400);
            try{count(db,"xenopa",1,0);count(db,"rupena",1,0);}
            catch(AssertionError failure){
                ui(i,()->{
                    var s=service();
                    var receipt=(EditorInsertionReceipt)field(s,"inputReceipt");
                    android.util.Log.e("ConfirmedUsesQA","Host paste failure: known="+receipt.known()+
                        " leftLength="+receipt.left().length()+" rightLength="+receipt.right().length()+
                        " stale="+receipt.stale()+" monitorHadText="+field(s,"monitorHadText")+
                        " composing="+field(s,"composingExternal")+" mode="+field(s,"mode")+
                        " revision="+field(s,"predictionRevision")+" rendered="+field(s,"lastCandidateRevision")+
                        " actualLength="+e.length()+" caret="+e.getSelectionStart()+"/"+e.getSelectionEnd());
                });
                throw failure;
            }
            ui(i,()->e.setText(""));SystemClock.sleep(200);
            count(db,"xenopa",1,0);count(db,"rupena",1,0);
            // The diagnostic is machine-generated data, not a writing
            // sample. Test a real host Paste and the persistent IME clipboard.
            String diagnostic="KontextTastatur 0.56.0 – Leistungsdiagnose\n"+
                "Model: LFM2.5 230M QAD Q4_0\nAndroid API: 31\n"+
                "Saved unique words: 1749\nConfirmed word uses: 7499\n"+
                "LLM-Laufzeit: Median 282 ms (20 Messungen), zuletzt 513 ms.\n"+
                "Tokenberechnung: 3 Batches, 22 Tokens, 0 wiederverwendete und 1 verworfene Pfade.\n"+
                "Timing samples, oldest first (milliseconds; final six columns are counts):\n"+
                "sample,total,planning,editor,statistics,candidates,queue,model_start_jni_other,context,token_inference,selection,display,batches,tokens,reused_paths,pruned_paths,prompt_tokens,reused_context_tokens\n"+
                "1,254,56,1,2,6,12,1,19,128,22,7,1,14,0,0,26,25\n";
            drained(db);
            long priorWords=scalar(db,"SELECT coalesce(sum(typed),0) FROM words");
            long priorPairs=scalar(db,"SELECT coalesce(sum(cnt),0) FROM pairs");
            long priorTriples=scalar(db,"SELECT coalesce(sum(cnt),0) FROM triples");
            long priorTokens=scalar(db,"SELECT coalesce(sum(cnt),0) FROM token_pairs");
            ui(i,()->{cb.setPrimaryClip(ClipData.newPlainText("KontextTastatur Debug",diagnostic));e.onTextContextMenuItem(android.R.id.paste);});
            untilText(i,e,diagnostic);SystemClock.sleep(400);
            ui(i,()->e.setText(""));untilText(i,e,"");SystemClock.sleep(300);
            action(i,"showMode",String.class,"clipboard");
            String preview=diagnostic.length()>300?diagnostic.substring(0,300)+"…":diagnostic;
            clipRow(i,preview,false);untilText(i,e,diagnostic);SystemClock.sleep(400);
            ui(i,()->e.setText(""));untilText(i,e,"");SystemClock.sleep(300);
            action(i,"showMode",String.class,"letters");
            drained(db);
            if(priorWords!=scalar(db,"SELECT coalesce(sum(typed),0) FROM words")||
                priorPairs!=scalar(db,"SELECT coalesce(sum(cnt),0) FROM pairs")||
                priorTriples!=scalar(db,"SELECT coalesce(sum(cnt),0) FROM triples")||
                priorTokens!=scalar(db,"SELECT coalesce(sum(cnt),0) FROM token_pairs"))
                throw new AssertionError("Generated diagnostic contaminated personal learning");
            android.util.Log.i("ConfirmedUsesQA","PASS both diagnostic paste paths leave all learning totals unchanged");
            report.append("PASS: real IME repeated typed sentences, Send/host clear, selected word, exact triple, stable center rank, paste including final word, no copy learning, clipboard long-press up/down/delete, Android editor paste.\n");
        }finally{
            ui(i,()->{if(original[0]!=null)cb.setPrimaryClip(original[0]);else if(android.os.Build.VERSION.SDK_INT>=28)cb.clearPrimaryClip();a.finish();});
        }
    }
}
