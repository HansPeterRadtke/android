package com.hans.android.adaptivekeyboard;

import android.content.Context;
import java.io.File;
import java.util.*;

/** Actual installed Android model, not a mock decoder. Synthetic input only. */
final class LineContextCheck {
    private static String norm(String x){return TextContext.normalize(x);}
    private static GemmaPrompt.Request request(PredictionModel p,String before){
        TextContext tc=TextContext.fromBeforeCursor(before);
        String lang=LanguageContext.detect(before,p);
        return PersonalContextPrompt.request(p,before,tc,p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,lang),Collections.emptyList());
    }
    private static Map<String,Double> snapshot(List<GemmaPrompt.ScoredWord> raw){
        Map<String,Double> out=new TreeMap<>();
        for(var w:raw){if(!Double.isFinite(w.logProbability))throw new AssertionError("Nonfinite score");out.put(w.word,w.logProbability);}return out;
    }
    static void run(Context context,StringBuilder report)throws Exception{
        File model=new File(new File(context.getNoBackupFilesDir(),LocalModelStore.DIRECTORY),LocalModelStore.NAME);
        if(!LocalModelStore.verify(model))throw new AssertionError("Existing model unavailable; no download attempted");
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        String[][] cases={{"The results are ready.","P","Please"},{"Please check the backup.","T","Thank"},{"Die Ergebnisse sind fertig.","I","Ich"},{"Bitte prüfe die Sicherung.","B","Bitte"}};
        int checked=0;try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model unavailable");e.optimization(2);
            for(String[] c:cases)for(String delimiter:List.of("\n","\n\n  ","\r\n","\r")){
                String base=c[0]+delimiter;
                GemmaPrompt.Request r=request(p,base+c[1]);
                if(!r.completed.equals(base)||!r.prompt.endsWith(base)||!r.fragment.equals(c[1]))throw new AssertionError("Lost literal context");
                if(!request(p,base).prompt.equals(r.prompt))throw new AssertionError("Prefix changed completed context");
                if(request(p,c[0]+" "+c[1]).prompt.equals(r.prompt))throw new AssertionError("Line break collapsed to space");
                // Score the same supplied candidate in the actual Android JNI
                // and verify that changing the prefix does not alter its path.
                r=new GemmaPrompt.Request(r.prompt,r.completed,r.fragment,r.evidence,List.of(c[2]));
                e.clear();var raw=e.predict(model,r,6,1,Collections.emptyList(),()->true);
                var warm=e.predict(model,r,6,1,Collections.emptyList(),()->true);
                var lower=GemmaPrompt.rankGenerated(Collections.emptyList(),raw,r,3);
                if(raw.isEmpty()||raw.size()>6||lower.isEmpty()||!snapshot(raw).equals(snapshot(warm)))throw new AssertionError("Invalid candidate or cache result");
                if(lower.stream().anyMatch(w->TokenHistory.isSymbol(w)||!GemmaPrompt.compatible(w,c[1])))throw new AssertionError("Invalid active prefix");
                var excluded=List.of(lower.get(0));e.clear();var filtered=e.predict(model,r,6,1,excluded,()->true);var other=GemmaPrompt.rankGenerated(excluded,filtered,r,3);
                if(other.stream().anyMatch(w->norm(w).equals(norm(excluded.get(0))))||filtered.size()>6)throw new AssertionError("Cross-row exclusion failed");
                report.append(c[0]).append(" separator length ").append(delimiter.length()).append(" prefix ").append(c[1]).append(" -> ").append(lower).append('\n');checked++;
            }
        }
        if(checked!=16)throw new AssertionError("Incomplete line check");
        report.append("PASS: sixteen Android line-context predictions, literal boundaries, compatible words, cache parity and separate rows verified.\n");
    }
}
