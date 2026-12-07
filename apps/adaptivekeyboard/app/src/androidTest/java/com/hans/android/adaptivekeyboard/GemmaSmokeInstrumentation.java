package com.hans.android.adaptivekeyboard;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.File;
import java.util.*;

/** On-device smoke test. Uses synthetic text and a private model download.
 * No learning-database modification, default-IME change or user text reads.
 */
public final class GemmaSmokeInstrumentation extends Instrumentation {
    private Bundle args;
    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);args=arguments;start();}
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
            result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            report.append("FAILED: ").append(failure).append('\n');
            result.putString("stream",report.toString());finish(Activity.RESULT_CANCELED,result);
        }
    }
}
