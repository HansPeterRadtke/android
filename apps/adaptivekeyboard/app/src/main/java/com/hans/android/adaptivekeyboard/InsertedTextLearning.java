package com.hans.android.adaptivekeyboard;

import java.util.ArrayList;
import java.util.List;

/** Counts tokens actually inserted, not text merely copied or already present.
 * A pasted final word is confirmed even without a trailing separator.
 * Context comes from the actual editor text, never from a predicted word. */
final class InsertedTextLearning {
    record Use(String word,String previous,String beforePrevious,String tokenPrevious,boolean symbol) {}
    static List<Use> uses(String left,String inserted,boolean joinDraft) {
        return uses(left,inserted,joinDraft,GeneratedDiagnostic.spans(inserted));
    }
    static List<Use> uses(String left,String inserted,boolean joinDraft,
            List<GeneratedDiagnostic.Span> excluded) {
        List<Use> result=new ArrayList<>();
        if(inserted==null||inserted.isEmpty())return result;
        int offset=0;
        String context=left;
        boolean join=joinDraft;
        for(GeneratedDiagnostic.Span report:excluded){
            if(report.start()>offset)
                ordinaryUses(result,context,inserted.substring(offset,report.start()),join);
            // Do not create fictitious transitions from a report's last
            // column name to the user's next real sentence.
            offset=report.end();context="";join=false;
        }
        if(offset<inserted.length())
            ordinaryUses(result,context,inserted.substring(offset),join);
        return result;
    }
    private static void ordinaryUses(List<Use> result,String left,String inserted,boolean joinDraft){
        String context=left==null?"":left;
        // A literal paste may continue an unconfirmed typed word. Otherwise
        // each paste is a new confirmed use even when two clips are adjacent.
        if(!joinDraft&&!GrammarTokens.activeWord(context).isEmpty())context+=" ";
        int boundary=context.length();
        String full=context+inserted;
        for(var t:GrammarTokens.tokenize(full)) {
            if(t.end<=boundary)continue;
            String before=full.substring(0,t.start);
            String previousToken=GrammarTokens.lastToken(before);
            if(previousToken.isEmpty()||before.endsWith("\n")||before.endsWith("\r"))
                previousToken=TokenHistory.START;
            if(t.word&&PersonalNextWords.valid(t.text)) {
                TextContext c=TextContext.fromBeforeCursor(full.substring(0,t.end));
                result.add(new Use(t.text,c.previous,c.beforePrevious,previousToken,false));
            } else if(!t.word&&TokenHistory.isSymbol(t.text)&&t.start>=boundary) {
                result.add(new Use(t.text,"","",previousToken,true));
            }
        }
    }
}
