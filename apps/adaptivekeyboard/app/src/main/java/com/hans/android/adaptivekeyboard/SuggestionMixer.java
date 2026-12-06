package com.hans.android.adaptivekeyboard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Ranked suggestions: recorded usage first, then model, then safe cold-start defaults. */
public final class SuggestionMixer {
    private SuggestionMixer() {}
    private static String normalized(String value) {
        return value==null?"":value.toLowerCase(Locale.GERMAN).replace('’','\'').trim();
    }
    // No hand-written word lists: suggestions must come from real personal,
    // lexicon, corpus or model evidence, never arbitrary filler words.
    public static List<String> merge(List<String> personal,List<String> fallback,
                                     int limit,String typedPrefix) {
        if(limit<=0)return java.util.Collections.emptyList();
        List<String> output=new ArrayList<>(limit);
        Set<String> keys=new HashSet<>(limit*3);
        append(output,keys,personal,limit,typedPrefix);
        append(output,keys,fallback,limit,typedPrefix);
        return output;
    }
    /** Punctuation has the same right to a slot as an observed word.
     * Keep the strongest word first, then a confirmed punctuation suggestion,
     * rather than hiding every punctuation observation behind three words.
     */
    public static List<String> personalAndSymbols(List<String> personal,List<String> observed,
                                                   int limit,String prefix) {
        if(limit<=0)return java.util.Collections.emptyList();
        if(TokenHistory.isSymbol(prefix))return merge(observed,java.util.Collections.emptyList(),limit,prefix);
        List<String> marks=new ArrayList<>();
        if(observed!=null)for(String word:observed)
            if(TokenHistory.isSymbol(word))marks.add(word);
        if(marks.isEmpty())return merge(personal,observed,limit,prefix);
        List<String> combined=new ArrayList<>();
        if(personal!=null&&!personal.isEmpty())combined.add(personal.get(0));
        combined.add(marks.get(0));
        if(personal!=null)combined.addAll(personal.subList(Math.min(1,personal.size()),personal.size()));
        combined.addAll(marks.subList(1,marks.size()));
        return merge(combined,observed,limit,prefix);
    }
    /** Preserve useful one-edit typo corrections rather than filtering them. */
    private static boolean compatible(String token,String typed) {
        if(token.startsWith(typed))return true;
        if(typed.length()<3 || token.isEmpty())return false;
        int n=typed.length();
        for(int length=Math.max(1,n-1);length<=Math.min(token.length(),n+1);length++) {
            if(oneEdit(typed,token.substring(0,length)))return true;
        }
        return false;
    }
    private static boolean oneEdit(String a,String b) {
        if(Math.abs(a.length()-b.length())>1)return false;
        int i=0,j=0,errors=0;
        while(i<a.length() && j<b.length()) {
            if(a.charAt(i)==b.charAt(j)){i++;j++;continue;}
            if(++errors>1)return false;
            if(a.length()>b.length())i++;
            else if(a.length()<b.length())j++;
            else if(i+1<a.length()&&j+1<b.length()&&a.charAt(i)==b.charAt(j+1)
                 &&a.charAt(i+1)==b.charAt(j)) {i+=2;j+=2;}
            else {i++;j++;}
        }
        return errors+(i<a.length()?1:0)+(j<b.length()?1:0)<=1;
    }
    private static void append(List<String> output,Set<String> keys,List<String> values,
                               int limit,String prefix) {
        if(values==null)return;
        String typed=normalized(prefix);
        for(String candidate:values) {
            if(output.size()>=limit)return;
            if(candidate==null || candidate.isBlank())continue;
            String token=normalized(candidate);
            if(!compatible(token,typed))continue;
            if(keys.add(token))output.add(candidate);
        }
    }
}
