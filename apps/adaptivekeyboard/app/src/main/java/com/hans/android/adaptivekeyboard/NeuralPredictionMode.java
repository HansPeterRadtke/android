package com.hans.android.adaptivekeyboard;

/** Reversible prediction policy; changing it never modifies learning data. */
enum NeuralPredictionMode {
    CLASSIC("classic","Klassisch (frühere Wortvorhersage mit Satzzeichen)"),
    ORIGINAL("original","Original 0.40 (LLM nur Wörter)"),
    EXTENDED("extended","Erweiterte Personalisierung (0.45, experimentell)");

    static final String PREFERENCE="neural_prediction_mode";
    final String key,label;
    NeuralPredictionMode(String key,String label){this.key=key;this.label=label;}
    static NeuralPredictionMode fromStored(String value){
        for(NeuralPredictionMode m:values())if(m.key.equals(value))return m;
        return CLASSIC;
    }
    boolean extended(){return this==EXTENDED;}
    boolean symbols(){return this!=ORIGINAL;}
}
