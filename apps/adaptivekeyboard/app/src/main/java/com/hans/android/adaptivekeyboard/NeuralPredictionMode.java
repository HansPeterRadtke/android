package com.hans.android.adaptivekeyboard;

/** The model and stored observations are unchanged by this policy choice. */
enum NeuralPredictionMode {
    DIRECT("direct_context","Direkter Textkontext (Standard)"),
    CLASSIC("gemma034_symbols","Gemma 0.34 (mit Satzzeichen)"),
    ORIGINAL("gemma034_words","Gemma 0.34 Original (LLM nur Wörter)");

    // This recovery starts with the measured direct-context policy.
    // The earlier preference is retained, not rewritten.
    static final String PREFERENCE="prediction_policy_048";
    final String key,label;
    NeuralPredictionMode(String key,String label){this.key=key;this.label=label;}
    static NeuralPredictionMode fromStored(String value){
        for(NeuralPredictionMode m:values())if(m.key.equals(value))return m;
        return DIRECT;
    }
    boolean symbols(){return this!=ORIGINAL;}
    boolean direct(){return this==DIRECT;}
}
