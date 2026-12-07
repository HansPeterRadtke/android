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
            List<GemmaPrompt.ScoredWord> cancelled=e.predict(model,q,6,4,Collections.emptyList(),()->checks.incrementAndGet()<7);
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
    @Override public void onStart(){
        StringBuilder report=new StringBuilder();Bundle result=new Bundle();
        try{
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
