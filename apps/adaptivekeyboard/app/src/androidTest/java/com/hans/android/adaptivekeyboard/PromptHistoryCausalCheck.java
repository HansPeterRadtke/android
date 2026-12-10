package com.hans.android.adaptivekeyboard;

import android.content.Context;
import java.io.File;
import java.util.*;

/** Test-only controlled intervention on the actual installed Android model. */
final class PromptHistoryCausalCheck {
    private static String norm(String x){return TextContext.normalize(x);}
    // A six-candidate decoder can legitimately omit either reference.
    // Compare membership/rank; do not pretend a missing path has a measured score.
    private static int preference(List<GemmaPrompt.ScoredWord> raw,String a,String b){
        Double x=null,y=null;
        for(var w:raw){if(norm(w.word).equals(norm(a)))x=w.logProbability;if(norm(w.word).equals(norm(b)))y=w.logProbability;}
        if(x==null&&y==null)return 0;
        if(x==null)return -1;if(y==null)return 1;
        return Double.compare(x,y);
    }
    private static List<String> snapshot(List<GemmaPrompt.ScoredWord> raw){
        List<String> out=new ArrayList<>();for(var w:raw)out.add(w.word+":"+w.logProbability);return out;
    }
    private static void train(PredictionModel p,String phrase){
        String a="",b="";
        for(GrammarTokens.Token t:GrammarTokens.tokenize(phrase))if(t.word&&PersonalNextWords.valid(t.text)){p.learnTyped(t.text,a,b);b=a;a=t.text;}
    }
    static void run(Context context,StringBuilder report)throws Exception{
        File model=new File(new File(context.getNoBackupFilesDir(),LocalModelStore.DIRECTORY),LocalModelStore.NAME);
        if(!LocalModelStore.verify(model))throw new AssertionError("Existing model bytes not verified; no download attempted");
        String[][] fixtures={{"I usually drink ","I rarely drink ","tea","coffee"},{"Ich trinke gerne ","Sie trinkt gerne ","Tee","Kaffee"}};
        int checked=0,rankWins=0,reverseWins=0;
        try(GemmaEngine e=new GemmaEngine()){
            if(!e.ready(model))throw new AssertionError("Model unavailable");e.optimization(2);
            for(String[] f:fixtures){
                String[] base=new String[2];List<List<String>> baseRaw=new ArrayList<>();
                for(int profile=0;profile<2;profile++){
                    PredictionModel p=new PredictionModel();CommonLexiconCase.seed(p);
                    for(int i=0;i<10;i++)for(int c=0;c<2;c++)train(p,f[c]+f[2+(c^profile)]);
                    for(int i=0;i<2;i++)for(int c=0;c<2;c++)for(int a=0;a<2;a++)train(p,f[c]+f[2+a]);
                    String before=f[0];TextContext tc=TextContext.fromBeforeCursor(before);String lang=LanguageContext.detect(before,p);
                    List<GemmaPrompt.Evidence> evidence=p.gemmaEvidence("",tc.previous,tc.beforePrevious,lang);
                    Map<String,Integer> tr=new HashMap<>(),pair=new HashMap<>();for(var v:evidence){tr.put(norm(v.word),v.triple);pair.put(norm(v.word),v.pair);}
                    if(tr.getOrDefault(norm(f[2+profile]),0)!=12||tr.getOrDefault(norm(f[2+(profile^1)]),0)!=2||pair.getOrDefault(norm(f[2]),0)!=14||pair.getOrDefault(norm(f[3]),0)!=14)throw new AssertionError("Exact counts not balanced: "+tr+" "+pair);
                    List<String> supplied=Arrays.asList(f[2],f[3]);GemmaPrompt.Request q=PersonalContextPrompt.request(p,before,tc,evidence,supplied);
                    base[profile]=q.prompt;e.clear();baseRaw.add(snapshot(e.predict(model,q,6,1,Collections.emptyList(),()->true)));
                    String label="de".equals(lang)?"Bisherige Fortsetzungen: ":"Previous continuations: ";
                    for(int mode=0;mode<2;mode++){
                        String left=f[2+(profile^mode)],right=f[2+(profile^mode^1)];
                        String prompt=label+left+", "+right+"\n\n"+q.completed;
                        GemmaPrompt.Request r=new GemmaPrompt.Request(prompt,q.completed,q.fragment,q.evidence,supplied);
                        e.clear();List<GemmaPrompt.ScoredWord> raw=e.predict(model,r,6,1,Collections.emptyList(),()->true);
                        int m=preference(raw,f[2],f[3]);boolean aligned=(profile==0?m:-m)>0;
                        if(mode==0&&aligned)rankWins++;if(mode==1&&(profile==0?m:-m)<0)reverseWins++;
                        List<String> upper=Arrays.asList(f[2],f[3]);
                        e.clear();var actual=e.predict(model,r,6,1,upper,()->true);var lower=GemmaPrompt.rankGenerated(upper,actual,r,3);
                        if(actual.size()>6||lower.size()>3||lower.stream().anyMatch(v->upper.stream().anyMatch(u->norm(u).equals(norm(v)))))throw new AssertionError("Six-to-three invariant failed");
                        report.append(lang).append(" profile=").append(profile).append(" order=").append(mode).append(" diagnostic preference=").append(m).append(" raw=").append(snapshot(raw)).append(" lower=").append(lower).append('\n');
                        checked++;
                    }
                }
                if(!base[0].equals(base[1])||!baseRaw.get(0).equals(baseRaw.get(1)))throw new AssertionError("Baseline invariant not reproduced: "+baseRaw);
                report.append("Existing production prompt identical after 12:2/2:12 history swap; identical six-candidate output ").append(baseRaw.get(0)).append('\n');
            }
        }
        if(checked!=8)throw new AssertionError("Incomplete ordered conditions: "+checked);
        report.append("Rank direction wins ").append(rankWins).append("/4; deliberately reversed direction wins ").append(reverseWins).append("/4.\n");
        report.append("PASS: Android causal prompt check, 8 ordered conditions; original model and database untouched.\n");
    }
}
