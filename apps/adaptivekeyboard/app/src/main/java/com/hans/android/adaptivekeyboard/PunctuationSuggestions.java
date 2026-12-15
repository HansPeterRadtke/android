package com.hans.android.adaptivekeyboard;

import java.util.ArrayList;
import java.util.List;

/** Contextual insertion validity, independent of scores and stored counts.
 * Manual typing is deliberately unaffected, including intentional punctuation runs. */
final class PunctuationSuggestions {
    private final String active,last;
    private PunctuationSuggestions(String active,String last){
        this.active=active;this.last=last;
    }
    static PunctuationSuggestions forEditor(String before){
        String text=before==null?"":before;
        return new PunctuationSuggestions(GrammarTokens.activeSymbol(text),lastOnLine(text));
    }
    static PunctuationSuggestions forRequest(String completed,String activePrefix){
        return new PunctuationSuggestions(TokenHistory.isSymbol(activePrefix)?activePrefix:"",
            lastOnLine(completed==null?"":completed));
    }
    private static String lastOnLine(String text){
        // A newline ends the punctuation context, even with indentation.
        int line=Math.max(text.lastIndexOf('\n'),text.lastIndexOf('\r'));
        return GrammarTokens.lastToken(text.substring(line+1));
    }
    boolean allows(String candidate){
        if(!TokenHistory.isSymbol(candidate))return true;
        // Never offer a no-op completion of an existing symbol run.
        if(candidate.equals(active))return false;
        // A suggested extension replaces the active prefix; all other
        // suggestions append. Judge the *actual* newly inserted suffix.
        String suffix=!active.isEmpty()&&candidate.startsWith(active)?
            candidate.substring(active.length()):candidate;
        if(suffix.isEmpty()||candidate.contains(",,"))return false;
        // A comma is a phrase separator, not a repeatable sentence-ending
        // run. Closing quotes/brackets and technical symbols remain possible.
        if(last.endsWith(",")&&",;:.!?…".indexOf(suffix.codePointAt(0))>=0)return false;
        // With whitespace between marks, repeating a single prose separator
        // is not a completion. Intentional contiguous !, ? and ... runs
        // still work via the extension path.
        if(active.isEmpty()&&last.equals(candidate)&&
            candidate.codePointCount(0,candidate.length())==1&&
            ",;:.!?…".indexOf(candidate.codePointAt(0))>=0)return false;
        return true;
    }
    List<String> filter(List<String> values){
        List<String> result=new ArrayList<>(values.size());
        for(String value:values)if(allows(value))result.add(value);
        return result;
    }
}
