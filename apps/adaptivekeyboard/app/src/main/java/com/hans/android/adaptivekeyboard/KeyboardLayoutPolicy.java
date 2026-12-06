package com.hans.android.adaptivekeyboard;

/** Keyboard layout changes do not invalidate the current text prediction context. */
final class KeyboardLayoutPolicy {
    private KeyboardLayoutPolicy() {}
    static boolean predictsIn(String mode) {
        return "letters".equals(mode) || "symbols".equals(mode);
    }
    static String afterDelimiter(String mode,String symbol) {
        // Ordinary space after numeric/symbol entry resumes alphabetic typing.
        return "symbols".equals(mode) && " ".equals(symbol)?"letters":mode;
    }
}
