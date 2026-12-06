package com.hans.android.adaptivekeyboard;

/** One insert per explicit suggestion selection. Never leave a trailing space
 * that can separate the user's next punctuation mark from the word.
 * The pending boundary is virtual: model ranking sees a completed word,
 * while the editor receives a real separator only when needed.
 */
final class SuggestionSpacing {
    private enum Last { NONE, WORD, SYMBOL }
    private Last last=Last.NONE;
    private String expectedTail="";

    static final class WordInsertion {
        final String text;
        final int removePrefix;
        final boolean addedSpace;
        WordInsertion(String text,int removePrefix,boolean addedSpace) {
            this.text=text;this.removePrefix=removePrefix;this.addedSpace=addedSpace;
        }
    }
    private static String tail(String value) {
        return value.substring(Math.max(0,value.length()-120));
    }
    synchronized void clear() {last=Last.NONE;expectedTail="";}
    synchronized boolean matches(String before) {
        return last!=Last.NONE && before!=null && expectedTail.equals(tail(before));
    }
    /** Avoid an expensive InputConnection read on every ordinary letter tap. */
    synchronized boolean hasPendingManualBoundary() {return last==Last.WORD;}
    /** Only immediately consecutive word selections, not punctuation chains. */
    synchronized boolean pendingWord(String before) {
        return last==Last.WORD && matches(before);
    }
    /** A typed letter or digit needs the deferred separator only when the
     * preceding text still ends with the word explicitly selected by the user.
     * Special characters, including apostrophes, remain literal and attached.
     * This pure policy is shared by the letter and number key paths.
     */
    synchronized String manualCharacter(String before,String value,boolean replacingSelection) {
        if(value==null || value.isEmpty())return value;
        if(replacingSelection || !pendingWord(before))return value;
        int first=value.codePointAt(0);
        if(!Character.isLetterOrDigit(first))return value;
        return " "+value;
    }
    /** A selected but unseparated word is *complete* for predictions. */
    synchronized String predictionText(String before) {
        if(before!=null && last==Last.WORD && matches(before))return before+" ";
        return before==null?"":before;
    }
    static boolean isClosingSeparator(String s) {
        if(s==null || s.isEmpty())return false;
        int last=s.codePointBefore(s.length());
        return last==',' || last=='.' || last=='!' || last=='?' || last==';' ||
            last==':' || last=='…' || last==')' || last==']' || last=='}' ||
            last=='”' || last=='»';
    }
    synchronized WordInsertion word(String before,String typedPrefix,String value) {
        String text=before==null?"":before;
        int prefix=typedPrefix==null?0:typedPrefix.length();
        boolean following=matches(text);
        // After choosing a word, its final letters must NOT be mistaken for
        // a user-typed prefix on the next suggestion tap.
        if(following && last==Last.WORD)prefix=0;
        prefix=Math.min(prefix,text.length());
        String left=text.substring(0,text.length()-prefix);
        boolean spaceNeeded=!left.isEmpty() && !Character.isWhitespace(left.charAt(left.length()-1)) &&
            !Character.isSpaceChar(left.charAt(left.length()-1)) &&
            ((following && last==Last.WORD) || isClosingSeparator(left));
        // A symbol such as @ or a hyphen is a connector, not a separator.
        return new WordInsertion((spaceNeeded?" ":"")+value,prefix,spaceNeeded);
    }
    synchronized void committedWord(String before,WordInsertion word) {
        String text=before==null?"":before;
        String result=text.substring(0,Math.max(0,text.length()-word.removePrefix))+word.text;
        last=Last.WORD;expectedTail=tail(result);
    }
    synchronized void committedSymbol(String before,String inserted,int replacedPrefix) {
        String text=before==null?"":before;
        if(!matches(text)) {clear();return;}
        int n=Math.min(Math.max(0,replacedPrefix),text.length());
        last=Last.SYMBOL;
        expectedTail=tail(text.substring(0,text.length()-n)+inserted);
    }
}
