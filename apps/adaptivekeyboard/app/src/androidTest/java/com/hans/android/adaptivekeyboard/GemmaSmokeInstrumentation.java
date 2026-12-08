package com.hans.android.adaptivekeyboard;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.File;
import java.util.*;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** On-device smoke test. Uses synthetic text and a private model download.
 * No learning-database modification, default-IME change or user text reads.
 */
public final class GemmaSmokeInstrumentation extends Instrumentation {
    private Bundle args;
    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);args=arguments;start();}
    private static List<String> words(JSONArray a)throws JSONException{
        List<String> out=new ArrayList<>();
        for(int i=0;i<a.length();i++)out.add(a.getString(i));
        return out;
    }
    private static double median(List<Double> values){
        List<Double> sorted=new ArrayList<>(values);Collections.sort(sorted);
        int n=sorted.size();return n%2==0?(sorted.get(n/2-1)+sorted.get(n/2))/2:sorted.get(n/2);
    }
    private void latencyComparison(File model,StringBuilder report)throws Exception{
        JSONArray groups;
        try(InputStream in=getContext().getAssets().open("latency_cases.json")){
            groups=new JSONArray(new String(in.readAllBytes(),StandardCharsets.UTF_8));
        }
        List<Double> baseline=new ArrayList<>(),optimized=new ArrayList<>(),baseWarm=new ArrayList<>(),optWarm=new ArrayList<>();
        long[][] totals=new long[2][11];
        int samples=0;Random rng=new Random(12934);
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Latency runtime did not load");
            for(int g=0;g<groups.length();g++){
                JSONArray group=groups.getJSONArray(g);
                List<List<String>> expected=new ArrayList<>(),actual=new ArrayList<>();
                List<Integer> order=new ArrayList<>(Arrays.asList(0,2));Collections.shuffle(order,rng);
                for(int mode:order){
                    e.optimization(mode);
                    String lastPrompt=null;
                    for(int i=0;i<group.length();i++){
                        JSONObject row=group.getJSONObject(i);
                        String prompt=row.getString("prompt"),fragment=row.getString("fragment");
                        List<String> upper=words(row.getJSONArray("upper"));
                        GemmaPrompt.Request req=new GemmaPrompt.Request(prompt,"",fragment,
                            Collections.emptyList(),words(row.getJSONArray("candidates")));
                        long start=System.nanoTime();
                        List<GemmaPrompt.ScoredWord> raw=e.predict(model,req,6,3,upper,()->true);
                        List<String> lower=GemmaPrompt.rankGenerated(upper,raw,req,3);
                        double ms=(System.nanoTime()-start)/1e6;
                        long[] m=e.metrics();
                        if(m.length!=11||m[4]<=0)throw new AssertionError("Missing native measurements");
                        boolean same=prompt.equals(lastPrompt);lastPrompt=prompt;
                        int index=mode==0?0:1;
                        for(int k=0;k<m.length;k++)totals[index][k]+=m[k];
                        if(mode==0){baseline.add(ms);expected.add(lower);if(same)baseWarm.add(ms);}
                        else{optimized.add(ms);actual.add(lower);if(same)optWarm.add(ms);}
                        for(String word:lower)if(!GemmaPrompt.compatible(word,fragment)||
                            upper.stream().anyMatch(x->TextContext.normalize(x).equals(TextContext.normalize(word))))
                            throw new AssertionError("Invalid/duplicate latency suggestion");
                    }
                }
                if(!expected.equals(actual))throw new AssertionError("Latency output parity failed group "+g+": "+expected+" / "+actual);
                samples+=group.length();
            }
            // Cancel during the first alternative batch, then verify the
            // surviving prompt/branch state behaves exactly like a cold run.
            GemmaPrompt.Request q=GemmaPrompt.request("The guitar needs new st","st",Collections.emptyList(),Collections.emptyList());
            e.optimization(0);
            java.util.concurrent.atomic.AtomicInteger checks=new java.util.concurrent.atomic.AtomicInteger();
            List<GemmaPrompt.ScoredWord> cancelled=e.predict(model,q,6,4,Collections.emptyList(),()->checks.incrementAndGet()<9);
            if(!cancelled.isEmpty()||e.metrics()[7]!=1)throw new AssertionError("Cancellation not exercised after first batch: "+checks+" / "+Arrays.toString(e.metrics()));
            List<String> resumed=GemmaPrompt.rankGenerated(Collections.emptyList(),e.predict(model,q,6,4,Collections.emptyList(),()->true),q,3);
            e.clear();
            List<String> fresh=GemmaPrompt.rankGenerated(Collections.emptyList(),e.predict(model,q,6,4,Collections.emptyList()),q,3);
            if(fresh.isEmpty()||!fresh.equals(resumed))throw new AssertionError("Stale branch corrupted the model state");
            report.append("Stale prediction cancelled after one alternative batch; subsequent output matches cold state.\n");
        }
        report.append(String.format(Locale.US,"Latency parity %d/%d; baseline median %.1f ms; optimized median %.1f ms; same-prompt median %.1f -> %.1f ms%n",
            samples,samples,median(baseline),median(optimized),median(baseWarm),median(optWarm)));
        for(int i=0;i<2;i++)report.append(String.format(Locale.US,"Latency stages mode %d mean ms: context %.2f selection %.2f alternatives %.2f ranking %.2f total %.2f, mean batches %.2f tokens %.2f reused %.2f pruned %.2f%n",
            i==0?0:2,totals[i][0]/(samples*1e6),totals[i][1]/(samples*1e6),totals[i][2]/(samples*1e6),totals[i][3]/(samples*1e6),totals[i][4]/(samples*1e6),
            totals[i][7]/(double)samples,totals[i][8]/(double)samples,totals[i][9]/(double)samples,totals[i][10]/(double)samples));
    }
    private static android.widget.TextView findText(android.view.View view,String text,boolean exact){
        if(view instanceof android.widget.TextView){
            android.widget.TextView label=(android.widget.TextView)view;
            String value=label.getText().toString();
            if(exact?value.equals(text):value.startsWith(text))return label;
        }
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.widget.TextView found=findText(group.getChildAt(i),text,exact);
                if(found!=null)return found;
            }
        }
        return null;
    }
    private void checkedUi(Runnable action)throws Exception{
        java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{try{action.run();}catch(Throwable e){failure.set(e);}});
        if(failure.get()!=null)throw new AssertionError("UI verification failed",failure.get());
    }
    private void debugCopyCheck(StringBuilder report)throws Exception{
        android.content.Intent intent=new android.content.Intent(getTargetContext(),SettingsActivity.class);
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        PredictionTimings.clear();
        long[] metrics=new long[11];
        metrics[0]=10_000_000;metrics[2]=250_000_000;metrics[4]=260_000_000;
        metrics[7]=3;metrics[8]=20;metrics[9]=2;metrics[10]=4;
        PredictionTimings.record(new PredictionTimings.Sample(0,55_000_000,0,60_000_000,70_000_000,
            75_000_000,335_000_000,340_000_000,metrics));
        Activity activity=startActivitySync(intent);
        android.content.ClipboardManager clipboard=(android.content.ClipboardManager)
            activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        android.content.ClipData[] original=new android.content.ClipData[1];
        android.widget.TextView[] status=new android.widget.TextView[1];
        String[] oldText=new String[1];
        boolean[] saved={false};
        try{
            waitForIdleSync();
            long until=SystemClock.elapsedRealtime()+5000;
            while(!activity.hasWindowFocus()&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(100);
            checkedUi(()->{
                if(!activity.hasWindowFocus()||clipboard==null)throw new AssertionError("Clipboard test activity not focused");
                original[0]=clipboard.getPrimaryClip();
                saved[0]=true;
                status[0]=findText(activity.getWindow().getDecorView(),"LLM-Laufzeit:",false);
                if(status[0]==null||!status[0].isTextSelectable())throw new AssertionError("Diagnostics are not selectable");
                if(!status[0].getText().toString().contains("340 ms"))throw new AssertionError("Synthetic timing sample not visible");
                status[0].requestFocus();
                oldText[0]=status[0].getText().toString();
                android.text.Selection.setSelection((android.text.Spannable)status[0].getText(),0,3);
            });
            PredictionTimings.record(new PredictionTimings.Sample(0,0,0,0,0,0,0,500_000_000,new long[11]));
            SystemClock.sleep(800);
            checkedUi(()->{
                if(!status[0].hasSelection()||!oldText[0].contentEquals(status[0].getText()))
                    throw new AssertionError("Live polling destroyed the user's selection");
                android.widget.TextView copy=findText(activity.getWindow().getDecorView(),"Debug-Bericht kopieren",true);
                if(!(copy instanceof android.widget.Button)||!copy.isEnabled()||!copy.performClick())
                    throw new AssertionError("Debug copy button unavailable");
            });
            SystemClock.sleep(400);
            checkedUi(()->{
                android.content.ClipData data=clipboard.getPrimaryClip();
                if(data==null||data.getItemCount()!=1)throw new AssertionError("Clipboard missing report");
                String actual=data.getItemAt(0).getText().toString();
                if(!actual.startsWith("KontextTastatur 0.46.0 – Leistungsdiagnose")||
                    !actual.contains("CPU ABI:")||!actual.contains("Inference threads:")||!actual.contains("Prediction policy:")||
                    !actual.contains("Saved unique words:")||!actual.contains("Selected suggestion uses:")||
                    !actual.contains("Saved distinct symbol runs:")||!actual.contains("Confirmed symbol uses:")||
                    !actual.endsWith(PredictionTimings.debugReport())||
                    !actual.contains("2,500,0,0,0,0,0,0,0,0,0,500,0,0,0,0"))
                    throw new AssertionError("Clipboard did not receive complete latest report");
            });
            report.append("PASS: live diagnostic text selectable; polling preserves selection; one-tap copy puts complete current report and both numeric samples in Android clipboard.\n");
        }finally{
            checkedUi(()->{
                if(saved[0]){
                    if(original[0]!=null)clipboard.setPrimaryClip(original[0]);
                    else if(android.os.Build.VERSION.SDK_INT>=28)clipboard.clearPrimaryClip();
                }
                activity.finish();
            });
            PredictionTimings.clear();
        }
    }
    private void stableContextCheck(File model,StringBuilder report)throws Exception{
        PredictionModel p=new PredictionModel();
        String base="I checked the machine this morning. The previous installation is running normally, but I want to verify the newest build. Please open the ";
        String[] words={"file","folder","settings","report","app","dashboard","project","repository","release"};
        for(int i=0;i<words.length;i++){
            int count=90-i*9;
            p.restoreWord(words[i],count,0);
            p.restorePair("the",words[i],count);
            p.restoreTriple("open","the",words[i],count);
        }
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model not ready for context test");
            e.optimization(2);
            String previous=null;
            int reused=0,steps=0;
            for(String fragment:Arrays.asList("","r","re","rep","repo","rep","report","")){
                String before=base+fragment;
                TextContext tc=TextContext.fromBeforeCursor(before);
                String lang=LanguageContext.detect(before,p);
                List<GemmaPrompt.Evidence> history=p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,lang);
                List<String> candidates=Arrays.asList("repository","report","release","file","folder");
                GemmaPrompt.Request original=GemmaPrompt.request(before,tc.prefix,history,candidates);
                GemmaPrompt.Request request=GemmaPrompt.contextStableRequest(p,before,tc,history,candidates);
                if(!request.candidates.equals(original.candidates))
                    throw new AssertionError("Prefix-dependent candidates changed");
                if(previous!=null&&!previous.equals(request.prompt))
                    throw new AssertionError("Context changed while editing unfinished word");
                long start=System.nanoTime();
                List<GemmaPrompt.ScoredWord> raw=e.predict(model,request,6,6,Collections.emptyList(),()->true);
                long elapsed=(System.nanoTime()-start)/1_000_000;
                long[] m=e.metrics();
                if(m[4]<=0||m[5]<=0)throw new AssertionError("Missing context metrics");
                if(previous!=null){
                    if(m[5]!=m[6])throw new AssertionError("Context was recalculated: "+m[6]+"/"+m[5]);
                    reused++;
                }
                List<String> lower=GemmaPrompt.rankGenerated(Collections.emptyList(),raw,request,3);
                for(String word:lower)if(!GemmaPrompt.compatible(word,fragment))
                    throw new AssertionError("Invalid generated word");
                report.append("Synthetic prefix ").append(fragment).append(": context ")
                    .append(m[6]).append('/').append(m[5]).append(" tokens reused; ")
                    .append(elapsed).append(" ms; ").append(lower).append('\n');
                previous=request.prompt;steps++;
            }
            if(reused!=steps-1)throw new AssertionError("Incomplete context reuse");
            report.append("PASS: complete context reuse on ").append(reused).append('/')
                .append(steps-1).append(" successive edits; model-scored candidate rules retained.\n");
        }
    }
    private void openingCheck(File model,StringBuilder report)throws Exception{
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Opening model unavailable");
            e.optimization(2);
            for(String seed:Arrays.asList("","I ","Ich ","We ","Wir ")){
                p.clearLearningData();e.clear();String text=seed;
                for(int i=0;i<10;i++){
                    TextContext tc=TextContext.fromBeforeCursor(text);
                    String lang=LanguageContext.detect(text,p);
                    List<GemmaPrompt.Evidence> evidence=p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,lang);
                    GemmaPrompt.Request request=GemmaPrompt.contextStableRequest(p,text,tc,evidence,Collections.emptyList());
                    List<String> lower=GemmaPrompt.rankGenerated(Collections.emptyList(),
                        e.predict(model,request,6,6,Collections.emptyList(),()->true),request,3);
                    if(lower.isEmpty())throw new AssertionError("No opening predictions for "+text);
                    String selected=lower.get(0);
                    if(i==0&&Arrays.asList("q","question","text").contains(TextContext.normalize(selected)))
                        throw new AssertionError("Opening prompt artifact "+selected);
                    TextContext prev=TextContext.fromBeforeCursor(text);
                    if(!prev.previous.isEmpty()&&TextContext.normalize(prev.previous).equals(TextContext.normalize(prev.beforePrevious))&&
                        TextContext.normalize(prev.previous).equals(TextContext.normalize(selected)))
                        throw new AssertionError("Third repeated word: "+text+selected);
                    text+=selected+" ";
                }
                report.append("Synthetic selection from ").append(seed.isEmpty()?"empty":seed.trim())
                    .append(": ").append(text.trim()).append('\n');
            }
        }
        report.append("PASS: five ten-word opening rollouts; no Q/Text initial artifact or unsupported triple repetition.\n");
    }
    private void prefillCheck(File model,StringBuilder report)throws Exception{
        String prompt="Previously used words and frequencies: file=90, folder=70, settings=60, report=50. Text: I checked the machine this morning. The previous installation is running normally, but I want to verify the newest build. Please open the";
        GemmaPrompt.Request q=new GemmaPrompt.Request(prompt,"Please open the","rep",
            Collections.emptyList(),Arrays.asList("report","repository","repeated"));
        List<String> upper=Collections.singletonList("reply");
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model not ready for prefill test");
            List<String> reference=null;
            for(int chunk:new int[]{128,32,16}){
                e.prefillChunk(chunk);
                long started=System.nanoTime();
                java.util.concurrent.atomic.AtomicInteger checks=new java.util.concurrent.atomic.AtomicInteger();
                List<GemmaPrompt.ScoredWord> cancelled=e.predict(model,q,6,8,upper,()->checks.incrementAndGet()<6);
                double cancelMs=(System.nanoTime()-started)/1e6;
                if(!cancelled.isEmpty()||e.metrics()[7]!=0)
                    throw new AssertionError("Cancelled prefill produced alternatives");
                List<String> resumed=GemmaPrompt.rankGenerated(upper,e.predict(model,q,6,8,upper,()->true),q,3);
                long[] m=e.metrics();
                if(m[6]!=Math.min(m[5],chunk))throw new AssertionError("Incorrect partial-prefix reuse: "+Arrays.toString(m));
                e.clear();
                List<String> fresh=GemmaPrompt.rankGenerated(upper,e.predict(model,q,6,8,upper,()->true),q,3);
                if(fresh.isEmpty()||!fresh.equals(resumed))throw new AssertionError("Cancelled prefill corrupted output");
                if(reference==null)reference=fresh;
                else if(!reference.equals(fresh))throw new AssertionError("Prefill chunk changes the suggested words");
                e.clear();checks.set(0);
                e.predict(model,q,6,8,upper,()->checks.incrementAndGet()<6);
                GemmaPrompt.Request diff=GemmaPrompt.request("Ich habe heute die Ergebnisse überprüft. Jetzt brauche ich die Date","Date",Collections.emptyList(),Arrays.asList("Datei","Dateien"));
                List<String> diverged=GemmaPrompt.rankGenerated(Collections.emptyList(),
                    e.predict(model,diff,6,8,Collections.emptyList(),()->true),diff,3);
                e.clear();
                List<String> expected=GemmaPrompt.rankGenerated(Collections.emptyList(),
                    e.predict(model,diff,6,8,Collections.emptyList(),()->true),diff,3);
                if(expected.isEmpty()||!expected.equals(diverged))throw new AssertionError("Divergent context cache corruption");
                report.append(String.format(Locale.US,"Chunk %d: canceled after %.1f ms; retained %d/%d tokens; output parity and divergent context passed%n",
                    chunk,cancelMs,m[6],m[5]));
            }
            report.append("CPU kernel: ").append(GemmaEngine.runtimeVariant).append('\n');
            report.append("PASS: bounded prefill cancellation and exact partial-context reuse.\n");
        }
    }
    private static void await(java.util.concurrent.CountDownLatch latch)throws Exception{
        if(!latch.await(10,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("Database operation timed out");
    }
    private void learningCheck(StringBuilder report)throws Exception{
        android.content.Context context=getTargetContext();
        String name="learning-verification-"+java.util.UUID.randomUUID()+".db";
        LearningDatabase db=new LearningDatabase(context,name);
        try{
            PredictionModel live=new PredictionModel();
            for(int i=0;i<2;i++){
                db.persist(live.learnTyped("archive","",""),"archive",1);
                db.persist(live.learnTyped("uses","archive",""),"uses",1);
                db.persist(live.learnSelection("Sn","SnapRAID","uses","archive"),"SnapRAID",1);
            }
            TokenHistory symbols=new TokenHistory();
            db.persistToken(symbols.learn("archive","?!???"));
            db.persistToken(symbols.learn("archive","?!???"));
            db.persistToken(symbols.learn("uses","!"));
            // The async disk queue must finish before the database is closed.
            java.util.concurrent.CountDownLatch written=new java.util.concurrent.CountDownLatch(1);
            db.readLearningStats(stats->written.countDown());await(written);
            db.close();
            if(!db.awaitClosed(10000))throw new AssertionError("Fixture database did not close");
            db=new LearningDatabase(context,name);
            PredictionModel restored=new PredictionModel();
            java.util.concurrent.CountDownLatch loaded=new java.util.concurrent.CountDownLatch(1);
            db.restoreAsync(restored,loaded::countDown);await(loaded);
            List<GemmaPrompt.Evidence> e=restored.gemmaEvidence("Sn","uses","archive","en");
            if(e.stream().noneMatch(x->x.word.equals("SnapRAID")&&x.typed==2&&x.selected==2&&x.pair==2&&x.triple==2))
                throw new AssertionError("Selected-word counters or contextual transitions were not restored");
            if(restored.personalPhrases("The archive failed overnight. Please check the").stream()
                    .noneMatch(x->x.text.equals("archive uses SnapRAID")&&x.count==2))
                throw new AssertionError("Restored phrase did not reach LLM context");
            java.util.concurrent.atomic.AtomicReference<LearningDatabase.LearningStats> value=new java.util.concurrent.atomic.AtomicReference<>();
            java.util.concurrent.CountDownLatch counted=new java.util.concurrent.CountDownLatch(1);
            db.readLearningStats(stats->{value.set(stats);counted.countDown();});await(counted);
            LearningDatabase.LearningStats stats=value.get();
            if(stats==null||stats.words!=3||stats.confirmed!=6||stats.manual!=4||stats.selected!=2||stats.pairs!=3||stats.triples!=1)
                throw new AssertionError("Incorrect durable learning counters");
            if(stats.independentlyTypedVocabulary!=2||stats.selectedOnlyVocabulary!=1)
                throw new AssertionError("Incorrect distinct source vocabulary counts");
            if(stats.symbolPairs!=2||stats.symbolUses!=3||stats.uniqueSymbols!=2)
                throw new AssertionError("Incorrect durable punctuation counters");
            TokenHistory restoredSymbols=new TokenHistory();
            java.util.concurrent.CountDownLatch marksLoaded=new java.util.concurrent.CountDownLatch(1);
            db.restoreTokensAsync(restoredSymbols,marksLoaded::countDown);await(marksLoaded);
            if(!restoredSymbols.predictSymbols("new","?",3).contains("?!???"))
                throw new AssertionError("Restored mixed punctuation run unavailable after prefix");
            report.append(stats.report()).append('\n');
            // A selected-only older record must also enter the learned index.
            db.getWritableDatabase().execSQL("INSERT INTO words(token,surface,typed,selected,last_used_ms) VALUES (?,?,?,?,?)",
                new Object[]{"skyvault","SkyVault",0,3,0});
            PredictionModel legacy=new PredictionModel();
            java.util.concurrent.CountDownLatch legacyLoaded=new java.util.concurrent.CountDownLatch(1);
            db.restoreAsync(legacy,legacyLoaded::countDown);await(legacyLoaded);
            if(legacy.gemmaEvidence("SkyV","the","open","en").stream().noneMatch(x->x.word.equals("SkyVault")&&x.selected==3))
                throw new AssertionError("Selected-only legacy record excluded");
            report.append("PASS: typed and selected uses, pairs and triples survive database close/reopen; restored phrases condition the model; selected-only records are indexed.\n");
        }finally{
            db.close();
            if(!db.awaitClosed(10000))throw new AssertionError("Fixture close timed out");
            context.deleteDatabase(name);
        }
    }
    private void personalizedContextCheck(File model,StringBuilder report)throws Exception{
        PredictionModel p=new PredictionModel();
        for(int i=0;i<3;i++){
            p.learnTyped("telescope","","");
            p.learnTyped("observes","telescope","");
            p.learnSelection("Ju","Jupiter","observes","telescope");
            p.learnTyped("telescope","","");
            p.learnTyped("needs","telescope","");
            p.learnTyped("calibration","needs","telescope");
        }
        String base="The telescope is ready tonight. We might observe ";
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model not ready");
            String previousPrompt=null;
            for(String fragment:Arrays.asList("","J","Ju","Jup")){
                String before=base+fragment;
                TextContext tc=TextContext.fromBeforeCursor(before);
                List<GemmaPrompt.Evidence> evidence=p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,"en");
                GemmaPrompt.Request req=GemmaPrompt.personalizedRequest(p,before,tc,evidence,Collections.emptyList());
                if(!req.prompt.contains("telescope observes Jupiter"))throw new AssertionError("Actual selected word phrase missing");
                if(previousPrompt!=null&&!req.prompt.equals(previousPrompt))throw new AssertionError("Personalization broke stable context");
                List<String> lower=GemmaPrompt.rankGenerated(Collections.emptyList(),
                    e.predict(model,req,6,9,Collections.emptyList(),()->true),req,3);
                long[] m=e.metrics();
                if(lower.isEmpty())throw new AssertionError("No native personalized prediction");
                if(previousPrompt!=null&&m[5]!=m[6])throw new AssertionError("Personalized prompt cache missed");
                report.append("Fragment ").append(fragment).append(": ").append(lower)
                    .append(", reused ").append(m[6]).append('/').append(m[5]).append(" context tokens\n");
                previousPrompt=req.prompt;
            }
        }
        report.append("PASS: actual observed personal phrase reaches native inference and complete context remains reusable.\n");
    }
    private void continuousContextCheck(File model,StringBuilder report)throws Exception{
        PredictionModel p=new PredictionModel();
        GemmaPrompt.Session session=new GemmaPrompt.Session();
        String[] texts={"The archive needs checking","The archive needs checking after",
            "The archive needs checking after the","The archive needs checking after the update"};
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model not ready");
            int reused=0;
            String previous=null;
            for(int i=0;i<texts.length;i++){
                String text=texts[i];
                GemmaPrompt.Request fresh=new GemmaPrompt.Request(
                    "Previously used words and frequencies: archive="+(10+i)+". Text: "+text,
                    text,"",Collections.emptyList(),Collections.emptyList());
                GemmaPrompt.Request req=session.stabilize(p,42,fresh,GemmaPrompt.PERSONAL_CONTEXT_WINDOW);
                if(previous!=null&&!req.prompt.startsWith(previous+" "))
                    throw new AssertionError("Stable prompt lost append-only context");
                List<String> lower=GemmaPrompt.rankGenerated(Collections.emptyList(),
                    e.predict(model,req,6,42,Collections.emptyList(),()->true),req,3,GemmaPrompt.REPETITION_STRENGTH);
                long[] m=e.metrics();
                if(lower.isEmpty())throw new AssertionError("Empty continuous predictions");
                if(i>0){
                    if(m[6]<=0||m[6]>=m[5])throw new AssertionError("Context was not incrementally reused: "+Arrays.toString(m));
                    reused++;
                }
                report.append("Synthetic append ").append(i).append(": reused ").append(m[6]).append('/').append(m[5]).append(" tokens, ").append(lower).append('\n');
                previous=req.prompt;
            }
            if(reused!=3)throw new AssertionError("Incomplete context reuse");
            GemmaPrompt.Request next=new GemmaPrompt.Request("A casual message: Please check this","Please check this","",
                Collections.emptyList(),Collections.emptyList());
            session.clear();
            GemmaPrompt.Request fresh=session.stabilize(p,43,next,GemmaPrompt.PERSONAL_CONTEXT_WINDOW);
            if(!fresh.prompt.equals(next.prompt))throw new AssertionError("Previous editor conditioning leaked");
        }
        report.append("PASS: model context reused across three complete word appends; refreshed personal evidence and editor isolation retained.\n");
    }
    private void punctuationCheck(File model,StringBuilder report)throws Exception{
        String[][] cases={
            {"What do you think","", "?", "?"},
            {"That works perfectly","", "!", "!"},
            {"I need two things","",":",":"},
            {"Yes","",",",","},
            {"What happened?","?","?!???","?!???"},
            {"Are you sure?!","?!","?!???","?!???"},
            {"Was ist passiert?","?","?!???","?!???"},
            {"Danke","", "!!!","!!!"},
            {"The price is 100","", "€","€"}
        };
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model not ready");
            int visible=0;
            for(String[] c:cases){
                e.clear();
                GemmaPrompt.Request req=GemmaPrompt.request(c[0],"",Collections.emptyList(),Collections.emptyList())
                    .withSymbols(c[1],Collections.singletonList(c[2]));
                List<GemmaPrompt.ScoredWord> raw=e.predict(model,req,6,1,Collections.emptyList(),()->true);
                List<String> lower=GemmaPrompt.rankGenerated(Collections.emptyList(),raw,req,3,1.0);
                if(raw.stream().noneMatch(v->v.word.equals(c[3])&&Double.isFinite(v.logProbability)))
                    throw new AssertionError("Exact symbol path was not model-scored");
                if(raw.stream().anyMatch(v->TokenHistory.isSymbol(v.word)&&
                    (!v.word.startsWith(c[1])||v.word.equals(c[1]))))
                    throw new AssertionError("Punctuation prefix corrupted");
                if(lower.stream().anyMatch(TokenHistory::isSymbol))visible++;
                report.append(c[0]).append(": ").append(lower).append('\n');
            }
            if(visible<2)throw new AssertionError("Model punctuation never reaches the lower row");
            report.append("PASS: nine real model-scored symbol contexts; nine exact symbol paths, including mixed punctuation runs; ").append(visible).append(" contexts display punctuation.\n");
        }
    }
    private void sourceMigrationCheck(StringBuilder report)throws Exception{
        android.content.Context context=getTargetContext();
        String name="source-migration-"+java.util.UUID.randomUUID()+".db";
        java.io.File file=context.getDatabasePath(name);
        file.getParentFile().mkdirs();
        try(android.database.sqlite.SQLiteDatabase legacy=
                android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file,null)){
        legacy.execSQL("CREATE TABLE words(token TEXT PRIMARY KEY, surface TEXT NOT NULL, typed INTEGER NOT NULL DEFAULT 0, selected INTEGER NOT NULL DEFAULT 0, last_used_ms INTEGER NOT NULL DEFAULT 0)");
        legacy.execSQL("CREATE TABLE pairs(prev TEXT NOT NULL, word TEXT NOT NULL, cnt INTEGER NOT NULL, PRIMARY KEY(prev,word))");
        legacy.execSQL("CREATE TABLE triples(prev2 TEXT NOT NULL, prev TEXT NOT NULL, word TEXT NOT NULL, cnt INTEGER NOT NULL, PRIMARY KEY(prev2,prev,word))");
        legacy.execSQL("CREATE TABLE choices(prev2 TEXT NOT NULL, prev TEXT NOT NULL, prefix TEXT NOT NULL, word TEXT NOT NULL, cnt INTEGER NOT NULL, last_selected_ms INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(prev2,prev,prefix,word))");
        legacy.execSQL("CREATE TABLE clipboard(value TEXT PRIMARY KEY, inserted INTEGER NOT NULL)");
        legacy.execSQL("CREATE TABLE rejections(prev2 TEXT NOT NULL, prev TEXT NOT NULL, prefix TEXT NOT NULL, word TEXT NOT NULL, cnt INTEGER NOT NULL, PRIMARY KEY(prev2,prev,prefix,word))");
        legacy.execSQL("CREATE TABLE next_recent(prev TEXT PRIMARY KEY, history TEXT NOT NULL)");
        legacy.execSQL("CREATE TABLE token_pairs(prev TEXT NOT NULL, next TEXT NOT NULL, cnt INTEGER NOT NULL, PRIMARY KEY(prev,next))");
        legacy.execSQL("CREATE TABLE token_recent(prev TEXT PRIMARY KEY, history TEXT NOT NULL)");
        legacy.execSQL("CREATE TABLE spacing_habits(kind TEXT NOT NULL, mark TEXT NOT NULL, spaced INTEGER NOT NULL, cnt INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(kind,mark,spaced))");

            legacy.execSQL("INSERT INTO words(token,surface,typed,selected) VALUES ('results','results',7,2)");
            legacy.execSQL("INSERT INTO pairs VALUES ('the','results',5)");
            legacy.execSQL("INSERT INTO triples VALUES ('compare','the','results',5)");
            legacy.execSQL("INSERT INTO token_pairs VALUES ('results','?!???',3)");
            legacy.setVersion(7);
        }
        LearningDatabase db=new LearningDatabase(context,name);
        try{
            PredictionModel restored=new PredictionModel();
            java.util.concurrent.CountDownLatch loaded=new java.util.concurrent.CountDownLatch(1);
            db.restoreAsync(restored,loaded::countDown);await(loaded);
            double legacyPrior=restored.authoredPrior("","the","compare").getOrDefault("results",0.0);
            if(legacyPrior<=0||legacyPrior>=1)throw new AssertionError("Legacy source evidence invented or lost");
            PredictionModel.Event m=restored.learnTyped("results","the","compare");
            db.persist(m,"results",1);
            PredictionModel.Event q=restored.learnSelection("","results","the","compare");
            db.persist(q,"results",1);
            PredictionModel.Event undone=restored.learnTyped("results","the","compare");
            db.persist(undone,"results",1);
            restored.undo(undone);db.persist(undone,"results",-1);
            java.util.concurrent.CountDownLatch written=new java.util.concurrent.CountDownLatch(1);
            db.readLearningStats(stats->written.countDown());await(written);
            db.close();
            if(!db.awaitClosed(10000))throw new AssertionError("Fixture close timed out");
            db=new LearningDatabase(context,name);
            PredictionModel again=new PredictionModel();
            java.util.concurrent.CountDownLatch reopened=new java.util.concurrent.CountDownLatch(1);
            db.restoreAsync(again,reopened::countDown);await(reopened);
            double expected=restored.authoredPrior("","the","compare").get("results");
            if(Math.abs(expected-again.authoredPrior("","the","compare").getOrDefault("results",0.0))>0.00001)
                throw new AssertionError("Source evidence changed after reopen");
            java.util.concurrent.atomic.AtomicReference<LearningDatabase.LearningStats> value=new java.util.concurrent.atomic.AtomicReference<>();
            java.util.concurrent.CountDownLatch counted=new java.util.concurrent.CountDownLatch(1);
            db.readLearningStats(stats->{value.set(stats);counted.countDown();});await(counted);
            LearningDatabase.LearningStats stats=value.get();
            if(stats==null||stats.words!=1||stats.confirmed!=9||stats.manual!=6||stats.selected!=3||
                stats.pairs!=1||stats.triples!=1||stats.symbolUses!=3||
                !Arrays.equals(stats.pairSources,new long[]{1,1,5})||
                !Arrays.equals(stats.tripleSources,new long[]{1,1,5}))
                throw new AssertionError("Migration changed existing counts or provenance");
            report.append(stats.report()).append('\n');
            report.append("PASS: schema 7 to 8 preserves legacy words, pairs, triples and symbols; new typed/selected sources and undo survive database reopen.\n");
        }finally{
            db.close();
            if(!db.awaitClosed(10000))throw new AssertionError("Fixture close timed out");
            context.deleteDatabase(name);
        }
    }
    private static void trainAuthoredFixture(PredictionModel p,String sentence,boolean selected){
        String a="",b="";
        for(GrammarTokens.Token t:GrammarTokens.tokenize(sentence)){
            if(!t.word){
                if(t.text.matches("[.!?]+")){a="";b="";}
                continue;
            }
            if(!PersonalNextWords.valid(t.text))continue;
            if(selected)p.learnSelection("",t.text,a,b);
            else p.learnTyped(t.text,a,b);
            b=a;a=t.text;
        }
    }
    private void authoredInferenceCheck(File model,StringBuilder report)throws Exception{
        // Reproduce the actual C6 benchmark, including the production
        // language lexicons and baseline ranking. An unseeded model cannot
        // resolve the short English phrase "Check it" and defaults to German.
        PredictionModel p=new PredictionModel();
        CommonLexiconCase.seed(p);
        BaselineNgrams ngrams=new BaselineNgrams();
        PhraseTable english;
        SentenceAssociations semantics;
        android.content.res.AssetManager assets=getTargetContext().getAssets();
        for(String lang:Arrays.asList("de","en")){
            JSONArray vocab;
            try(InputStream in=assets.open(lang+"_lexicon.json")){
                vocab=new JSONObject(new String(in.readAllBytes(),StandardCharsets.UTF_8)).getJSONArray("words");
            }
            for(int i=0;i<vocab.length();i++)p.addBaseWord(vocab.getString(i),i,lang);
            try(InputStream in=assets.open(lang+"_next_words.ngram")){ngrams.load(in,lang);}
        }
        try(InputStream in=assets.open("en_phrase_pairs.ngram")){english=new PhraseTable(in,"en");}
        try(InputStream in=assets.open("en_sentence_assoc.scx")){semantics=new SentenceAssociations(in);}
        p.setBaselineNgrams(ngrams);p.prepareForUse();
        trainAuthoredFixture(p,"Check it again using the same inputs.",false);
        trainAuthoredFixture(p,"Check it again before publishing.",false);
        for(int i=0;i<6;i++)for(String sentence:Arrays.asList(
            "Check it out on our website.","Check it for additional information.",
            "Check it and let us know.","Check it with your account."))
            trainAuthoredFixture(p,sentence,true);
        String before="Check it ";
        TextContext tc=TextContext.fromBeforeCursor(before);
        String language=LanguageContext.detect(before,p);
        if(!"en".equals(language))throw new AssertionError("Fixture language resolution failed: "+language);
        List<String> ranked=SuggestionMixer.merge(p.predictPersonal(tc.prefix,tc.previous,tc.beforePrevious,language,6),
            p.predict(tc.prefix,tc.previous,tc.beforePrevious,
                semantics.scoreCandidates(before,english.nextWordCandidates(before,24),true),language,6),6,tc.prefix);
        List<String> upper=SuggestionSlots.upper(ranked);
        List<GemmaPrompt.Evidence> evidence=p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,language);
        GemmaPrompt.Request base=GemmaPrompt.naturalPersonalRequest(p,before,tc,evidence,ranked)
            .withSymbols("",Collections.emptyList());
        if(!upper.equals(Arrays.asList("with","and","for")))throw new AssertionError("Unexpected baseline statistical ranking: "+upper);
        report.append("Fixture language: ").append(language).append(", statistical row: ").append(upper).append('\n');
        Map<String,Double> prior=p.authoredPrior(tc.prefix,tc.previous,tc.beforePrevious);
        GemmaPrompt.Request q=GemmaPrompt.authoredCandidates(p,base,prior,upper);
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model not ready");
            List<GemmaPrompt.ScoredWord> raw=e.predictAuthored(model,q,6,44,upper,()->true);
            if(raw.stream().noneMatch(v->v.word.equalsIgnoreCase("again")&&Double.isFinite(v.logProbability)))
                throw new AssertionError("Authored candidate was not scored");
            List<String> lower=GemmaPrompt.rankGenerated(upper,raw,q,3,1,prior,1.4);
            if(lower.stream().noneMatch(v->v.equalsIgnoreCase("again"))||
                lower.stream().anyMatch(upper::contains))
                throw new AssertionError("Authored candidate missing or duplicated: "+lower);
            report.append("Neural row: ").append(lower).append('\n');
        }
        report.append("PASS: prior affects actual model-scored candidate ranking, with independent statistical row.\n");
    }
    private void broaderHistoryCheck(File model,StringBuilder report)throws Exception{
        PredictionModel p=new PredictionModel();
        CommonLexiconCase.seed(p);
        BaselineNgrams ngrams=new BaselineNgrams();
        PhraseTable english;
        SentenceAssociations semantics;
        android.content.res.AssetManager assets=getTargetContext().getAssets();
        for(String lang:Arrays.asList("de","en")){
            JSONArray vocab;
            try(InputStream in=assets.open(lang+"_lexicon.json")){
                vocab=new JSONObject(new String(in.readAllBytes(),StandardCharsets.UTF_8)).getJSONArray("words");
            }
            for(int i=0;i<vocab.length();i++)p.addBaseWord(vocab.getString(i),i,lang);
            try(InputStream in=assets.open(lang+"_next_words.ngram")){ngrams.load(in,lang);}
        }
        try(InputStream in=assets.open("en_phrase_pairs.ngram")){english=new PhraseTable(in,"en");}
        try(InputStream in=assets.open("en_sentence_assoc.scx")){semantics=new SentenceAssociations(in);}
        p.setBaselineNgrams(ngrams);p.prepareForUse();
        JSONArray cases;
        try(InputStream in=getContext().getAssets().open("broader_history_cases.json")){
            cases=new JSONArray(new String(in.readAllBytes(),StandardCharsets.UTF_8));
        }
        int baseHits=0,broadHits=0;
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model not ready");
            for(int n=0;n<cases.length();n++){
                JSONObject c=cases.getJSONObject(n);
                p.clearLearningData();
                // Recreate old inclusive counts with known lexical source
                // counts but unknown individual pair/triple provenance.
                Map<String,int[]> counts=new LinkedHashMap<>();
                Map<String,Integer> pairs=new LinkedHashMap<>(),triples=new LinkedHashMap<>();
                for(int source=0;source<2;source++){
                    JSONArray texts=c.getJSONArray(source==0?"manual":"selected");
                    for(int i=0;i<(source==0?3:6);i++)for(String text:words(texts)){
                        String a="<bos>",b="";
                        for(GrammarTokens.Token t:GrammarTokens.tokenize(text)){
                            if(!t.word){
                                if(t.text.matches("[.!?]+")){a="<bos>";b="";}
                                continue;
                            }
                            if(!PersonalNextWords.valid(t.text))continue;
                            String word=TextContext.normalize(t.text);
                            int[] ct=counts.computeIfAbsent(word,k->new int[2]);
                            ct[0]++;if(source==1)ct[1]++;
                            pairs.merge(a+"\u0001"+word,1,Integer::sum);
                            if(!b.isEmpty()&&!a.equals("<bos>"))triples.merge(b+"\u0001"+a+"\u0001"+word,1,Integer::sum);
                            b=a.equals("<bos>")?"":a;a=word;
                        }
                    }
                }
                for(Map.Entry<String,int[]> x:counts.entrySet())p.restoreWord(x.getKey(),x.getValue()[0],x.getValue()[1]);
                for(Map.Entry<String,Integer> x:pairs.entrySet()){
                    String[] k=x.getKey().split("\u0001",-1);p.restorePair(k[0],k[1],x.getValue());
                }
                for(Map.Entry<String,Integer> x:triples.entrySet()){
                    String[] k=x.getKey().split("\u0001",-1);p.restoreTriple(k[0],k[1],k[2],x.getValue());
                }
                String before=c.getString("before");
                TextContext tc=TextContext.fromBeforeCursor(before);
                String language=LanguageContext.detect(before,p);
                List<String> ranked=SuggestionMixer.merge(p.predictPersonal(tc.prefix,tc.previous,tc.beforePrevious,language,6),
                    p.predict(tc.prefix,tc.previous,tc.beforePrevious,
                        semantics.scoreCandidates(before,english.nextWordCandidates(before,24),true),language,6),6,tc.prefix);
                List<String> upper=SuggestionSlots.upper(ranked);
                List<GemmaPrompt.Evidence> evidence=p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,language);
                GemmaPrompt.Request base=GemmaPrompt.naturalPersonalRequest(p,before,tc,evidence,ranked)
                    .withSymbols("",Collections.emptyList());
                Map<String,Double> prior=p.authoredPrior(tc.prefix,tc.previous,tc.beforePrevious);
                GemmaPrompt.Request normal=GemmaPrompt.authoredCandidates(p,base,prior,upper);
                e.clear();
                List<GemmaPrompt.ScoredWord> raw=prior.isEmpty()?e.predict(model,normal,6,45,upper,()->true):
                    e.predictAuthored(model,normal,6,45,upper,()->true);
                List<String> lower=GemmaPrompt.rankGenerated(upper,raw,normal,3,1,prior,1.4);
                PredictionModel.BroaderHistory broad=p.broaderHistory(base.completed,base.fragment,language);
                GemmaPrompt.Request q=GemmaPrompt.styleExamplesRequest(p,
                    GemmaPrompt.broaderCandidates(p,base,prior,broad,upper),language);
                e.clear();
                List<GemmaPrompt.ScoredWord> ar=e.predictAuthored(model,q,6,45,upper,()->true);
                List<String> improved=GemmaPrompt.rankGenerated(upper,ar,q,3,1,prior,1.4,broad.vocabulary,broad.topics,
                    GemmaPrompt.BROAD_PERSONAL_STRENGTH);
                Set<String> targets=new HashSet<>();
                for(String t:words(c.getJSONArray("targets")))targets.add(TextContext.normalize(t));
                boolean a=lower.stream().anyMatch(v->targets.contains(TextContext.normalize(v)));
                boolean b=improved.stream().anyMatch(v->targets.contains(TextContext.normalize(v)));
                if(a)baseHits++;if(b)broadHits++;
                if(improved.stream().anyMatch(upper::contains))throw new AssertionError("Duplicated statistical suggestion");
                report.append("Fixture ").append(n).append(": ").append(lower).append(" -> ").append(improved).append('\n');
            }
        }
        if(broadHits<=baseHits||broadHits<5)throw new AssertionError("Broader personal history failed: "+baseHits+" -> "+broadHits);
        report.append("PASS: real Android model with broader legacy vocabulary and observed examples: ")
            .append(baseHits).append('/').append(cases.length()).append(" -> ").append(broadHits).append('/').append(cases.length()).append('\n');
    }
    @Override public void onStart(){
        StringBuilder report=new StringBuilder();Bundle result=new Bundle();
        try{
            if(args!=null&&"true".equals(args.getString("source_migration_only"))){
                sourceMigrationCheck(report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            if(args!=null&&"true".equals(args.getString("learning_only"))){
                learningCheck(report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            if(args!=null&&"true".equals(args.getString("debug_copy_only"))){
                debugCopyCheck(report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            LocalModelStore store=LocalModelStore.get(getTargetContext());
            getTargetContext().getSharedPreferences("keyboard_settings",0).edit().putBoolean("neural_predictions",true).apply();
            store.resume();
            File dir=new File(getTargetContext().getNoBackupFilesDir(),LocalModelStore.DIRECTORY);
            File part=new File(dir,LocalModelStore.NAME+".part");
            boolean paused=false;
            long deadline=SystemClock.elapsedRealtime()+240000;
            while(!store.isReady()&&SystemClock.elapsedRealtime()<deadline){
                if(!paused&&part.length()>4*1024*1024&&part.length()<LocalModelStore.SIZE){
                    store.pause();paused=true;SystemClock.sleep(650);
                    report.append("Partial download retained: ").append(part.length()).append(" bytes\n");
                    store.resume();
                }
                SystemClock.sleep(200);
            }
            if(!store.isReady())throw new AssertionError("Model not ready: "+store.status());
            File model=store.file();
            if(!LocalModelStore.verify(model))throw new AssertionError("Downloaded bytes failed verification");
            report.append("LFM2.5 230M QAD Q4 bytes and SHA-256 verified; resume exercised: ").append(paused).append('\n');
            if(args!=null&&"true".equals(args.getString("broader_history_only"))){
                broaderHistoryCheck(model,report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            if(args!=null&&"true".equals(args.getString("authored_inference_only"))){
                authoredInferenceCheck(model,report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            if(args!=null&&"true".equals(args.getString("punctuation_only"))){
                punctuationCheck(model,report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            if(args!=null&&"true".equals(args.getString("continuous_context_only"))){
                continuousContextCheck(model,report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            if(args!=null&&"true".equals(args.getString("personalization_only"))){
                personalizedContextCheck(model,report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            if(args!=null&&"true".equals(args.getString("prefill_only"))){
                prefillCheck(model,report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            if(args!=null&&"true".equals(args.getString("opening_only"))){
                openingCheck(model,report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            if(args!=null&&"true".equals(args.getString("stable_context_only"))){
                stableContextCheck(model,report);
                result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
            }
            String[][] cases={
                {"I am thirsty, so I will drink a glass of ","","water"},
                {"To tighten the loose screw, I need a screw","screw","screwdriver"},
                {"Um die Schraube zu lösen, brauche ich einen Schrau","Schrau","Schraubendreher"},
                {"Auf der Wiese wachsen viele Blü","Blü","Blüten"},
                {"I need a scredriver","scredriver","screwdriver"},
                {"Ich trinke ein Glas Wasesr","Wasesr","Wasser"},
                {"The rain is heavy, so bring an uMb","uMb","umbrella"}
            };
            int targets=0;
            try(GemmaEngine e=new GemmaEngine()){
                for(String[] c:cases){
                    List<String> supplied=c[1].equals("scredriver")||c[1].equals("Wasesr")?Collections.singletonList(c[2]):Collections.emptyList();
                    GemmaPrompt.Request req=GemmaPrompt.request(c[0],c[1],Collections.emptyList(),supplied);
                    long t=SystemClock.elapsedRealtime();
                    List<GemmaPrompt.ScoredWord> words=e.predict(model,req,6,1,Collections.emptyList());
                    long elapsed=SystemClock.elapsedRealtime()-t;
                    if(words.isEmpty())throw new AssertionError("No native predictions for "+c[0]);
                    List<String> ranked=GemmaPrompt.rankGenerated(Collections.emptyList(),words,req,3);
                    if(ranked.isEmpty())throw new AssertionError("No valid predictions");
                    for(String w:ranked)if(!GemmaPrompt.compatible(w,c[1]))throw new AssertionError("Invalid prefix: "+w);
                    boolean hit=ranked.stream().anyMatch(w->w.equalsIgnoreCase(c[2]));
                    if(hit)targets++;
                    report.append(c[0]).append(" -> ").append(ranked).append(" | ").append(elapsed)
                        .append(" ms | target=").append(hit).append('\n');
                }
                List<GemmaPrompt.Evidence> evidence=Arrays.asList(new GemmaPrompt.Evidence("NXQ",90,0,30,0,0,.8),
                    new GemmaPrompt.Evidence("NXR",3,0,1,0,0,.1));
                GemmaPrompt.Request req=GemmaPrompt.request("We reviewed the build. Please deploy nx","nx",evidence,Collections.emptyList());
                List<GemmaPrompt.ScoredWord> words=e.predict(model,req,6,2,Arrays.asList("NXQ","NXR"));
                List<String> upper=Arrays.asList("NXQ","NXR");
                List<String> lower=GemmaPrompt.rankGenerated(upper,words,req,3);
                List<String> ranked=SuggestionSlots.compose(upper,lower);
                if(!ranked.subList(0,3).equals(Arrays.asList("NXQ","NXR","")))throw new AssertionError("Row boundary violated");
                for(String word:lower)if(words.stream().noneMatch(w->w.word.equals(word)))throw new AssertionError("Unscored lower row");
                report.append("Independent rows: ").append(ranked).append('\n');
                // LFM's hybrid attention/recurrent state must not be polluted
                // by parallel candidate branches or previous editor contexts.
                String[][] transitions={
                    {"The guitar needs new st","st"},
                    {"The guitar needs new str","str"},
                    {"The guitar needs new strings and a p","p"},
                    {"The guitar needs new st","st"},
                    {"Ich esse zum Frühstück ein Bröt","Bröt"},
                    {"",""},
                    {"Hel","Hel"}
                };
                for(String[] transition:transitions){
                    GemmaPrompt.Request q=GemmaPrompt.request(transition[0],transition[1],
                        Collections.emptyList(),Collections.emptyList());
                    List<GemmaPrompt.ScoredWord> warm=e.predict(model,q,6,2,Collections.emptyList());
                    List<String> warmWords=GemmaPrompt.rankGenerated(Collections.emptyList(),warm,q,3);
                    List<GemmaPrompt.ScoredWord> repeated=e.predict(model,q,6,2,Collections.emptyList());
                    List<String> repeatedWords=GemmaPrompt.rankGenerated(Collections.emptyList(),repeated,q,3);
                    if(!warmWords.equals(repeatedWords))throw new AssertionError("Repeated cache changed words: "+transition[0]+" "+warmWords+" / "+repeatedWords);
                    e.clear();
                    List<GemmaPrompt.ScoredWord> cold=e.predict(model,q,6,2,Collections.emptyList());
                    List<String> coldWords=GemmaPrompt.rankGenerated(Collections.emptyList(),cold,q,3);
                    if(!warmWords.equals(coldWords))throw new AssertionError("Warm/cold cache mismatch: "+transition[0]+" "+warmWords+" / "+coldWords);
                    if(warmWords.isEmpty())throw new AssertionError("No candidates in cache test: "+transition[0]);
                    report.append("Hybrid cache parity: ").append(transition[0]).append(" -> ").append(warmWords).append('\n');
                }
                e.clear();
                GemmaPrompt.Request next=GemmaPrompt.request("I want to drink some ","",Collections.emptyList(),Collections.emptyList());
                if(e.predict(model,next,3,3,Collections.emptyList()).isEmpty())throw new AssertionError("Cache reset failed");
            }
            report.append("Target-word hits: ").append(targets).append('/').append(cases.length).append('\n');
            latencyComparison(model,report);
            result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            report.append("FAILED: ").append(failure).append('\n');
            result.putString("stream",report.toString());finish(Activity.RESULT_CANCELED,result);
        }
    }
}
