package com.hans.android.adaptivekeyboard;

import java.util.*;

/** Keep the model's textual context separate from the user's statistical
 * evidence. Every candidate still has to receive a genuine model score.
 * Word selection never modifies the stored history or the current text.
 */
final class ContextPrediction {
    private ContextPrediction(){}
    static GemmaPrompt.Request prepare(GemmaPrompt.Request original,String language){
        String completed=original.completed;
        // A short genre hint only at the empty opening. No statistical
        // preamble is supplied alongside actual authored text.
        String prompt=completed.isEmpty()?("de".equals(language)?"Nachricht:":"Message:"):completed;
        return new GemmaPrompt.Request(prompt,completed,original.fragment,
            original.evidence,original.candidates,original.allowSymbols,original.symbolPrefix,
            original.symbolCandidates,false);
    }
    private static String norm(String x){return TextContext.normalize(x);}
    private static List<String> contextWords(String text){
        List<String> out=new ArrayList<>();
        for(GrammarTokens.Token t:GrammarTokens.tokenize(text))if(t.word)out.add(norm(t.text));
        if(out.size()>36)return new ArrayList<>(out.subList(out.size()-36,out.size()));
        return out;
    }
    static double repetition(List<String> words,String word){
        int n=words.size();if(n==0)return 0;
        int occurrences=0,near=100,pairs=0,triples=0,quads=0;
        for(int i=0;i<n;i++)if(words.get(i).equals(word)){
            occurrences++;near=n-i;
            if(i>0&&words.get(i-1).equals(words.get(n-1)))pairs++;
            if(n>=2&&i>=2&&words.get(i-2).equals(words.get(n-2))&&words.get(i-1).equals(words.get(n-1)))triples++;
            if(n>=3&&i>=3&&words.get(i-3).equals(words.get(n-3))&&words.get(i-2).equals(words.get(n-2))&&
                words.get(i-1).equals(words.get(n-1)))quads++;
        }
        // Do not propose a third consecutive copy or a third occurrence
        // of a whole local phrase. Explicitly typed prefixes are exempt.
        if(n>=2&&word.equals(words.get(n-1))&&word.equals(words.get(n-2)))return Double.POSITIVE_INFINITY;
        if(triples>=2||quads>0)return Double.POSITIVE_INFINITY;
        double penalty=near==1?4:0;
        boolean content=word.length()>=4&&!GemmaPrompt.commonRepetitionWord(word);
        if(content&&occurrences>=2)penalty+=Math.min(3.2,1.05*occurrences);
        if(content&&near<=5)penalty+=1.2;
        if(triples>0)penalty+=3.0;
        if(pairs>0&&(content||pairs>1))penalty+=Math.min(2.5,1.1*pairs);
        return penalty;
    }
    static List<String> rank(GemmaPrompt.Request r,List<GemmaPrompt.ScoredWord> raw,List<String> upper,int limit){
        Set<String> supplied=new HashSet<>();
        for(String word:r.candidates)supplied.add(norm(word));
        Map<String,GemmaPrompt.ScoredWord> eligible=new LinkedHashMap<>();
        boolean next=r.fragment.isEmpty();
        for(GemmaPrompt.ScoredWord w:raw){
            String key=norm(w.word);
            boolean symbol=r.allowSymbols&&next&&TokenHistory.isSymbol(w.word)&&
                w.word.startsWith(r.symbolPrefix)&&!w.word.equals(r.symbolPrefix);
            if(!Double.isFinite(w.logProbability)||(!symbol&&
                (!PersonalNextWords.valid(w.word)||!GemmaPrompt.compatible(w.word,r.fragment))))continue;
            if(!symbol&&!GemmaPrompt.exact(w.word,r.fragment)&&!supplied.contains(key))continue;
            GemmaPrompt.ScoredWord old=eligible.get(key);
            if(old==null||old.logProbability<w.logProbability)eligible.put(key,w);
        }
        double best=Double.NEGATIVE_INFINITY;
        for(GemmaPrompt.ScoredWord w:eligible.values())best=Math.max(best,w.logProbability);
        List<String> words=contextWords(r.completed);
        Map<String,Double> scores=new HashMap<>();
        for(Map.Entry<String,GemmaPrompt.ScoredWord> e:eligible.entrySet()){
            String key=e.getKey();GemmaPrompt.ScoredWord w=e.getValue();
            double score=w.logProbability;
            boolean symbol=TokenHistory.isSymbol(w.word);
            if(!symbol&&!GemmaPrompt.exact(w.word,r.fragment))score-=2;
            if(next){
                // If the most likely continuation is implausible due to
                // repetition, leave a slot blank instead of forcing an
                // arbitrary low-probability substitute.
                if(w.logProbability<best-5.0)continue;
                if(!symbol){
                    double repeated=repetition(words,key);
                    if(!Double.isFinite(repeated))continue;
                    score-=repeated;
                }
            }
            scores.put(key,score);
        }
        List<String> ordered=new ArrayList<>(scores.keySet());
        ordered.sort((a,b)->{int c=Double.compare(scores.get(b),scores.get(a));return c!=0?c:a.compareTo(b);});
        if(ordered.isEmpty()||limit<=0)return Collections.emptyList();
        List<String> out=new ArrayList<>();
        // Independent best word, even if the statistical row agrees.
        String first=ordered.get(0);out.add(eligible.get(first).word);
        Set<String> used=new HashSet<>();used.add(first);
        for(String w:upper)used.add(norm(w));
        for(String key:ordered)
            if(out.size()<limit&&used.add(key))out.add(eligible.get(key).word);
        return out;
    }
}
