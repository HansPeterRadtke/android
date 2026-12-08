package com.hans.android.adaptivekeyboard;

/** Restore the actual 0.34 model and word ranking; retain optional neural
 * punctuation without changing the existing private learning database. */
enum NeuralPredictionMode {
    CLASSIC("gemma034_symbols","Gemma 0.34 (mit Satzzeichen)"),
    ORIGINAL("gemma034_words","Gemma 0.34 Original (LLM nur Wörter)");

    // Old LFM choices are not interpreted as new Gemma choices.
    static final String PREFERENCE="gemma_recovery_mode";
    final String key,label;
    NeuralPredictionMode(String key,String label){this.key=key;this.label=label;}
    static NeuralPredictionMode fromStored(String value){
        for(NeuralPredictionMode m:values())if(m.key.equals(value))return m;
        return CLASSIC;
    }
    boolean symbols(){return this==CLASSIC;}
}
