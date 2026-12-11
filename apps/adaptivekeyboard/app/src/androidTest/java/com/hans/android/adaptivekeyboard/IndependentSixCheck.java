package com.hans.android.adaptivekeyboard;

import android.content.Context;
import java.io.File;
import java.util.*;

/** Same request and model; only the row already displayed changes. */
final class IndependentSixCheck {
    private static List<String> rankedScores(List<GemmaPrompt.ScoredWord> raw){
        List<String> r=new ArrayList<>();
        for(var w:raw){
            if(!Double.isFinite(w.logProbability))throw new AssertionError("Invalid native score");
            r.add(w.word+"="+Double.doubleToLongBits(w.logProbability));
        }
        return r;
    }
    static void run(Context context,StringBuilder report)throws Exception{
        File model=new File(new File(context.getNoBackupFilesDir(),LocalModelStore.DIRECTORY),LocalModelStore.NAME);
        if(!LocalModelStore.verify(model))throw new AssertionError("Existing model unavailable");
        PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
        String[] cases={"","I ","Please check the ser","Please check the ","Ich brauche ein Schrau","Ich möchte wissen ob ","Really?!","The file is missing."};
        int checked=0;
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model unavailable");
            for(int optimization:new int[]{1,2}){
                e.optimization(optimization);
                for(String before:cases){
                    TextContext tc=TextContext.fromBeforeCursor(before);
                    String lang=LanguageContext.detect(before,p);
                    List<String> supplied=List.of("server","service","series","second","der","Schraubendreher","Schrauben","Schraubenzieher","it","I","because","really");
                    var q=PersonalContextPrompt.request(p,before,tc,p.gemmaEvidence(tc.prefix,tc.previous,tc.beforePrevious,lang),supplied);
                    String sp=TokenHistory.isSymbol(TokenHistory.context(before).prefix)?TokenHistory.context(before).prefix:"";
                    q=q.withSymbols(sp,List.of("!","?","?!","!!!",".",","));
                    e.clear();var raw=e.predict(model,q,6,9,Collections.emptyList(),()->true);
                    if(raw.isEmpty()||raw.size()>6)throw new AssertionError("Invalid reference count: "+before);
                    var ref=rankedScores(raw);
                    List<String> first=raw.subList(0,Math.min(3,raw.size())).stream().map(x->x.word).toList();
                    List<String> constrained=q.candidates.subList(0,Math.min(3,q.candidates.size()));
                    List<String> marks=q.symbolCandidates.subList(0,Math.min(3,q.symbolCandidates.size()));
                    for(var upper:List.of(first,constrained,marks)){
                        e.clear();var changed=e.predict(model,q,6,9,upper,()->true);
                        if(!ref.equals(rankedScores(changed)))throw new AssertionError("Upper row changed independent raw six: "+before);
                        var warm=e.predict(model,q,6,9,upper,()->true);
                        if(!ref.equals(rankedScores(warm)))throw new AssertionError("Cache changed raw six: "+before);
                        var lower=GemmaPrompt.rankGenerated(upper,changed,q,3);
                        Set<String> seen=new HashSet<>();for(String v:upper)seen.add(TextContext.normalize(v));
                        if(lower.size()>3)throw new AssertionError("Too many lower candidates");
                        for(String v:lower)if(!seen.add(TextContext.normalize(v)))throw new AssertionError("Duplicate across rows");
                        checked++;
                    }
                }
            }
        }
        if(checked!=48)throw new AssertionError("Incomplete independence verification");
        report.append("PASS: 48 independent-six Android comparisons, cold/cache parity and post-ranking exclusion.\n");
    }
}
