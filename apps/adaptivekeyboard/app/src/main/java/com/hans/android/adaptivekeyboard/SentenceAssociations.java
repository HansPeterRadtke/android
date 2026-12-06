package com.hans.android.adaptivekeyboard;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/** Offline English word associations learned from public multiword sentences.
 * This is not a list of canned completions. It scores candidates from the
 * actual sentence, combining distant content words and observed phrases.
 */
final class SentenceAssociations {
    private static final class Row {
        final String[] terms;
        final float[] scores;
        Row(String[] terms,float[] scores) {this.terms=terms;this.scores=scores;}
        float get(String word) {
            for(int i=0;i<terms.length;i++)if(terms[i].equals(word))return scores[i];
            return 0;
        }
    }
    private final Map<String,Row> associations=new HashMap<>();
    private final int entries;
    SentenceAssociations(InputStream packed) throws IOException {
        int count=0;
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                new GZIPInputStream(packed),StandardCharsets.UTF_8))) {
            if(!"sentence-assoc\t1".equals(reader.readLine()))
                throw new IOException("Invalid sentence association data");
            String line;
            while((line=reader.readLine())!=null) {
                if(line.length()>4000 || associations.size()>15000)
                    throw new IOException("Excessive sentence association data");
                String[] columns=line.split("\t");
                if(columns.length<2 || columns.length>94)continue;
                String cue=columns[0];
                if(cue.length()>40 || cue.isEmpty())continue;
                String[] words=new String[columns.length-1];
                float[] weights=new float[columns.length-1];
                boolean valid=true;
                for(int i=1;i<columns.length;i++) {
                    int sep=columns[i].lastIndexOf(':');
                    if(sep<1) {valid=false;break;}
                    words[i-1]=columns[i].substring(0,sep);
                    try {weights[i-1]=Float.parseFloat(columns[i].substring(sep+1));}
                    catch(NumberFormatException invalidScore) {valid=false;break;}
                    if(!Float.isFinite(weights[i-1]) || weights[i-1]<0) {valid=false;break;}
                }
                if(valid) {associations.put(cue,new Row(words,weights));count+=words.length;}
            }
        }
        entries=count;
    }
    int size(){return entries;}

    /** Same conservative inflection reduction as the asset generator. */
    static String stem(String input) {
        if(input==null)return "";
        String word=input.toLowerCase(Locale.ROOT).replace('’','\'');
        int n=word.length();
        if(n>=7 && word.endsWith("ing"))word=word.substring(0,n-3);
        else if(n>=5 && word.endsWith("ied"))word=word.substring(0,n-3)+"y";
        else if(n>=5 && word.endsWith("ed"))word=word.substring(0,n-2);
        else if(n>=5 && word.endsWith("es"))word=word.substring(0,n-1);
        else if(n>=5 && word.endsWith("s") && !word.endsWith("ss"))word=word.substring(0,n-1);
        n=word.length();
        if(n>4 && word.charAt(n-1)==word.charAt(n-2) &&
           "aeiou".indexOf(word.charAt(n-1))<0)word=word.substring(0,n-1);
        return word;
    }

    /** Never rank tokens that were not offered by an attested corpus phrase
     * or the actual neural candidate generator.
     */
    Map<String,Double> scoreCandidates(String before,List<String> candidates) {
        return scoreCandidates(before,candidates,false);
    }
    Map<String,Double> scoreCandidates(String before,List<String> candidates,
                                       boolean attestedMultiwordPhrase) {
        if(candidates==null || candidates.isEmpty())return Collections.emptyMap();
        String sentence=before==null?"":before;
        String active=ChimeEnglish.activePrefix(sentence);
        String context=GrammarTokens.sentenceBeforePrefix(sentence,active);
        List<GrammarTokens.Token> words=GrammarTokens.tokenize(context);
        List<String> cues=new ArrayList<>();
        for(GrammarTokens.Token token:words)if(token.word)
            cues.add(stem(token.text));
        if(cues.isEmpty())return Collections.emptyMap();
        Map<String,Double> results=new HashMap<>();
        Set<String> seen=new HashSet<>();
        for(String raw:candidates) {
            if(raw==null || !PersonalNextWords.valid(raw))continue;
            String key=TextContext.normalize(raw);
            if(!seen.add(key))continue;
            String candidate=stem(key);
            double evidence=0;
            double distantTopicEvidence=0;
            for(int index=Math.max(0,cues.size()-9);index<cues.size();index++) {
                String cue=cues.get(index);
                Row row=associations.get(cue);
                if(row==null)continue;
                int distance=cues.size()-index;
                // Two most recent words are already handled by the normal
                // bigram/trigram. Distant content words explain the *topic*.
                double relevance=distance<=2?0.22:1.0;
                double direct=Math.min(14,row.get(candidate));
                double indirect=0;
                for(int neighbor=0;neighbor<Math.min(12,row.terms.length);neighbor++) {
                    if(row.scores[neighbor]<6)continue;
                    Row next=associations.get(row.terms[neighbor]);
                    if(next==null)continue;
                    indirect=Math.max(indirect,
                        0.35*Math.min(row.scores[neighbor]*0.5,next.get(candidate)));
                }
                double association=direct+Math.min(4,indirect);
                evidence+=relevance*association;
                if(distance>2)distantTopicEvidence+=association;
            }
            // A candidate attested after the *same two-word phrase* and
            // separately supported by an earlier content word is much more
            // credible than a generic completion of only the last word.
            // This uses corpus statistics, not a word/phrase whitelist.
            double collocation=attestedMultiwordPhrase && distantTopicEvidence>=0.5?
                Math.min(75,35*distantTopicEvidence):0;
            double score=Math.min(90,12*evidence)+collocation;
            // Explicit personal history remains first regardless of this score.
            if(score>2.0)results.put(key,Math.min(160,score));
        }
        return results;
    }
}
