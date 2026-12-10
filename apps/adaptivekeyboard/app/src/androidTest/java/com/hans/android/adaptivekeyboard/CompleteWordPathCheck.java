package com.hans.android.adaptivekeyboard;
import android.content.Context;
import java.io.File;
import java.util.*;
import org.json.*;

/** Actual native runtime comparison; fixed synthetic inputs. No handset data. */
final class CompleteWordPathCheck {
    private static final String[][] CASES={
        {"animation, clip, error, backup\n\nI am looking for the","ori"},
        {"animation, clip, error, backup\n\nI would like to know the","rea"},
        {"Animation, Clip, Dateien, Test\n\nIch brauche die genaue","Anz"},
        {"Animation, Clip, Dateien, Test\n\nBitte prüfe die alte","Sich"},
        {"Animation, Clip, Dateien, Test\n\nKannst du mir das andere",""},
        {"The results are ready.\n\n","Th"},
        {"The test is almost","fin"},
        {"Bitte prüfe die Sicherung.\n","B"}
    };
    private static GemmaPrompt.Request q(String p,String f,List<String> c){return new GemmaPrompt.Request(p,p,f,Collections.emptyList(),c);}
    private static List<GemmaPrompt.ScoredWord> predict(GemmaEngine e,File model,GemmaPrompt.Request q){return e.predict(model,q,6,1,Collections.emptyList(),()->true);}
    private static JSONArray snapshot(List<GemmaPrompt.ScoredWord> v)throws JSONException{JSONArray a=new JSONArray();for(var w:v)a.put(new JSONObject().put("word",w.word).put("score",w.logProbability));return a;}
    private static boolean same(List<GemmaPrompt.ScoredWord> a,List<GemmaPrompt.ScoredWord> b){if(a.size()!=b.size())return false;for(int i=0;i<a.size();i++)if(!a.get(i).word.equals(b.get(i).word)||Math.abs(a.get(i).logProbability-b.get(i).logProbability)>.001)return false;return true;}
    static void run(Context context,StringBuilder report,boolean cacheCheck)throws Exception{
        File model=new File(new File(context.getNoBackupFilesDir(),LocalModelStore.DIRECTORY),LocalModelStore.NAME);
        if(!LocalModelStore.verify(model))throw new AssertionError("Existing verified model required");
        JSONArray data=new JSONArray();int cacheCases=0;
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model unavailable");
            for(int i=0;i<CASES.length;i++){
                String p=CASES[i][0],f=CASES[i][1];GemmaPrompt.Request q=q(p,f,Collections.emptyList());
                e.optimization(1);var raw=predict(e,model,q);
                if(raw.isEmpty()||raw.size()>6||raw.stream().anyMatch(x->!Double.isFinite(x.logProbability)))throw new AssertionError("Invalid candidate set");
                data.put(new JSONObject().put("case",i).put("raw",snapshot(raw)));
                if(cacheCheck){
                    e.optimization(2);var cold=predict(e,model,q);var warm=predict(e,model,q);long[] metrics=e.metrics();
                    if(!same(raw,cold)||!same(cold,warm)||metrics[7]!=0||metrics[9]<warm.size())throw new AssertionError("Exact-request cache changed results "+i);
                    // Changed spelling alternatives and fragments must not
                    // inherit an incomplete result from the prior request.
                    List<String> supplied=List.of("original","originals","origin","orientation");
                    var changed=q(p,f,supplied);var warmChanged=predict(e,model,changed);e.clear();var coldChanged=predict(e,model,changed);
                    if(!same(warmChanged,coldChanged))throw new AssertionError("Candidate-list cache mismatch "+i);
                    var narrower=q(p,f+"n",Collections.emptyList());var narrowed=predict(e,model,narrower);e.clear();var coldNarrowed=predict(e,model,narrower);
                    if(!same(narrowed,coldNarrowed))throw new AssertionError("Prefix cache mismatch "+i);
                    // Switching punctuation mode also changes the request key.
                    var symbols=q(p,"",Collections.emptyList()).withSymbols("",List.of(".","!"));
                    var mixed=predict(e,model,symbols);e.clear();var coldMixed=predict(e,model,symbols);
                    if(!same(mixed,coldMixed))throw new AssertionError("Symbol cache mismatch "+i);
                    cacheCases++;
                }
            }
        }
        report.append("PATH_DATA ").append(data.toString()).append('\n');
        report.append("PASS: eight actual native bounded-search cases; cache controls ").append(cacheCases).append(".\n");
    }
}
