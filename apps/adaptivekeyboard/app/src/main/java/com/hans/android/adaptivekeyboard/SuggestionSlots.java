package com.hans.android.adaptivekeyboard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Two independently ranked rows, with fixed source boundaries.
 * The strongest candidate from each row remains centered. */
final class SuggestionSlots {
    static final int COUNT=6, ROW_COUNT=3;
    private static final int[] RANKS={1,0,2,4,3,5};
    private SuggestionSlots() {}
    static int rankForPosition(int position) {
        if(position<0 || position>=COUNT)throw new IndexOutOfBoundsException();
        return RANKS[position];
    }
    static List<String> upper(List<String> ranked) {
        List<String> out=new ArrayList<>(ROW_COUNT);
        append(out,new HashSet<>(),ranked,ROW_COUNT);
        return out;
    }
    /** Blank upper ranks never shift LLM candidates into the upper row.
     * Blank lower ranks are rendered as existing functional controls. */
    static List<String> compose(List<String> statistics,List<String> llm) {
        List<String> out=new ArrayList<>(COUNT);
        Set<String> seen=new HashSet<>();
        append(out,seen,statistics,ROW_COUNT);
        while(out.size()<ROW_COUNT)out.add("");
        append(out,seen,llm,COUNT);
        while(out.size()<COUNT)out.add("");
        return out;
    }
    /** The two rows may agree on their best candidate. The direct ranker
     * has already removed cross-row duplicates from the other LLM slots. */
    static List<String> composeIndependent(List<String> statistics,List<String> llm) {
        List<String> out=new ArrayList<>(COUNT);
        append(out,new HashSet<>(),statistics,ROW_COUNT);
        while(out.size()<ROW_COUNT)out.add("");
        append(out,new HashSet<>(),llm,COUNT);
        while(out.size()<COUNT)out.add("");
        return out;
    }
    private static void append(List<String> out,Set<String> seen,List<String> candidates,int limit) {
        for(String word:candidates) {
            if(out.size()>=limit)break;
            if(word==null||word.isBlank())continue;
            if(seen.add(TextContext.normalize(word)))out.add(word);
        }
    }
}
