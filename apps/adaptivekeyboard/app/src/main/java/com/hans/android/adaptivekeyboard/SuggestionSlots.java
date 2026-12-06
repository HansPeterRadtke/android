package com.hans.android.adaptivekeyboard;

/** Display order for six single-token suggestions in two three-button rows.
 * Each row has its best candidate centered; no phrase prediction slots exist.
 */
final class SuggestionSlots {
    static final int COUNT=6;
    private static final int[] RANKS={1,0,2,4,3,5};
    private SuggestionSlots() {}
    static int rankForPosition(int position) {
        if(position<0 || position>=COUNT)throw new IndexOutOfBoundsException();
        return RANKS[position];
    }
}
