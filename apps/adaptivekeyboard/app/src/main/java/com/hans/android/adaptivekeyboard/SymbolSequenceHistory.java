package com.hans.android.adaptivekeyboard;

/** Records complete, punctuation-only runs as first-class personalized tokens.
 * Replacing an unfinished run retracts its old count instead of treating
 * "!!!!" as four unrelated "!" observations. No raw sentences are stored.
 */
final class SymbolSequenceHistory {
    interface Persistence {void change(TokenHistory.Event event,int delta);}
    private TokenHistory.Event lastEvent;
    private String lastAfterTail="";

    void clear() {lastEvent=null;lastAfterTail="";}
    void rebind(java.util.Map<TokenHistory.Event,TokenHistory.Event> replayed){
        if(lastEvent!=null)lastEvent=replayed.getOrDefault(lastEvent,lastEvent);
    }
    private static String tail(String s) {
        return s.substring(Math.max(0,s.length()-100));
    }
    private boolean owns(String before,String prefix) {
        return lastEvent!=null && prefix.equals(lastEvent.next) &&
            tail(before).equals(lastAfterTail);
    }
    /** A literal symbol appended to the editor. */
    void append(String before,String literal,TokenHistory history,Persistence persistence) {
        if(!TokenHistory.isSymbol(literal)){clear();return;}
        String old=GrammarTokens.activeSymbol(before);
        String combined=old+literal;
        if(!TokenHistory.isSymbol(combined)) {
            clear();
            old="";
            combined=literal;
        }
        update(before,old,combined,history,persistence);
    }
    /** An explicit symbol suggestion has replaced the partial punctuation run. */
    void replace(String before,String chosen,TokenHistory history,Persistence persistence) {
        if(!TokenHistory.isSymbol(chosen)){clear();return;}
        update(before,GrammarTokens.activeSymbol(before),chosen,history,persistence);
    }
    private void update(String before,String old,String updated,TokenHistory history,
                        Persistence persistence) {
        String precedingText=before.substring(0,before.length()-old.length());
        String predecessor=GrammarTokens.lastToken(precedingText);
        if(predecessor.isEmpty())predecessor=TokenHistory.START;
        if(owns(before,old)) {
            history.undo(lastEvent);
            persistence.change(lastEvent,-1);
        }
        TokenHistory.Event next=history.learn(predecessor,updated);
        clear();
        if(next!=null) {
            persistence.change(next,1);
            lastEvent=next;
            lastAfterTail=tail(precedingText+updated);
        }
    }
    /** Deleting one last symbol revises the learned run, not its lifetime count. */
    void afterBackspace(String before,TokenHistory history,Persistence persistence) {
        String prefix=GrammarTokens.activeSymbol(before);
        if(!owns(before,prefix)) {clear();return;}
        TokenHistory.Event existing=lastEvent;
        history.undo(existing);
        persistence.change(existing,-1);
        String edited=prefix.substring(0,prefix.offsetByCodePoints(prefix.length(),-1));
        clear();
        if(TokenHistory.isSymbol(edited)) {
            TokenHistory.Event shortened=history.learn(existing.before,edited);
            if(shortened!=null) {
                persistence.change(shortened,1);
                lastEvent=shortened;
                lastAfterTail=tail(before.substring(0,before.length()-prefix.length())+edited);
            }
        }
    }
}
