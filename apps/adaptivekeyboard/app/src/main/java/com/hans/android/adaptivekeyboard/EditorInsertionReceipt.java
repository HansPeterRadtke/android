package com.hans.android.adaptivekeyboard;

/** Volatile, bounded editor observation. It is never persisted. Local
 * operations advance the expected text immediately, before async callbacks.
 * Only unambiguous externally inserted text is returned for learning.
 * Cursor movement, initial field contents and repeated callbacks are not uses. */
final class EditorInsertionReceipt {
    private static final int LIMIT=4096;
    private String left="",right="";
    private boolean known;
    private final java.util.ArrayDeque<String> pending=new java.util.ArrayDeque<>();
    private boolean stale;
    private static String key(String l,String r){return l+"\u0000"+r;}
    boolean stale(){return stale;}
    record Addition(String left,String text) {}
    void reset(){known=false;left="";right="";pending.clear();stale=false;}
    boolean known(){return known;}
    String left(){return left;}
    String right(){return right;}
    private static String tail(String s){return s.substring(Math.max(0,s.length()-LIMIT));}
    void baseline(String before,String after){
        left=tail(before==null?"":before);right=after==null?"":after;known=true;pending.clear();stale=false;
    }
    void localInsert(int removed,String text){
        if(!known)return;
        if(pending.size()>=128)pending.removeFirst();
        pending.addLast(key(left,right));
        left=tail(left.substring(0,Math.max(0,left.length()-removed))+text);
    }
    void localDelete(int removed){localInsert(removed,"");}
    Addition observe(String before,String after,boolean selection){
        before=tail(before==null?"":before);after=after==null?"":after;
        stale=false;
        if(!known){baseline(before,after);return null;}
        if(before.equals(left)&&after.equals(right)){
            pending.clear();return null;
        }
        // A remote editor can still return a previous acknowledged key
        // state. Do not lose or relearn the actual successful local commits.
        if(!selection&&pending.contains(key(before,after))){
            stale=true;return null;
        }
        Addition add=null;
        // Same right-hand text and a strict left extension is evidence of
        // an insertion, not ordinary caret motion. Ambiguous rolling-window changes are not counted.
        if(!selection&&right.equals(after)&&!before.equals(left)){
            if(before.startsWith(left)&&before.length()>left.length())
                add=new Addition(left,before.substring(left.length()));

        }
        baseline(before,after);
        return add;
    }
}
