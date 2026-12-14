package com.hans.android.adaptivekeyboard;

import java.util.*;
import java.util.function.ToIntFunction;

/** Non-destructive historical report evidence for the neural topic header.
 * The old database stores aggregate n-grams, not original messages. We
 * therefore never subtract from a stored count, invent provenance, or
 * remove a candidate from the statistical row. A conservative, bounded
 * estimate discounts only topic vocabulary supported by the report grammar. */
final class HistoricalDiagnosticProfile {
    private HistoricalDiagnosticProfile(){}
    private static final String SEP="\u0001";
    private static final String NUMBER="*";
    // Independent signatures from distinct lines. All must have an observed
    // manual-source count; old unknown-source counts do not establish it.
    private static final List<String> SIGNATURES=List.of(
        "saved\u0001unique\u0001words",
        "confirmed\u0001word\u0001uses",
        "available\u0001logical\u0001processors",
        "timing\u0001samples\u0001oldest",
        "oldest\u0001first\u0001milliseconds");
    private record Slot(String context,String word){}
    // Only the known fixed labels and numeric positions, never handset
    // values or private text. Optional fields have individually observed
    // witnesses; a missing field contributes zero.
    private static final String TEMPLATE="""
        KontextTastatur 0.56.0 – Leistungsdiagnose
        Model: LFM2.5 230M QAD Q4_0
        Prediction policy: context_statistics_symbols_054
        Android API: 123456789
        CPU ABI: arm64-v8a, armeabi-v7a, armeabi
        Available logical processors: 123456789
        Inference threads: 123456789
        Model status: LFM2.5 230M: geprüft, offline verfügbar
        Runtime: Lokale Laufzeit bereit
        CPU kernel: ARM64 DotProd
        Context chunk: 123456789 tokens

        Saved unique words: 123456789
        Confirmed word uses: 123456789
        Manually typed uses: 123456789
        Selected suggestion uses: 123456789
        Distinct independently typed words: 123456789
        Distinct selected-only words: 123456789
        Saved word pairs: 123456789
        Saved word triples: 123456789
        Pair target uses (typed / selected / older unknown): 123456789 / 123456789 / 123456789
        Triple target uses (typed / selected / older unknown): 123456789 / 123456789 / 123456789
        Saved distinct symbol runs: 123456789
        Saved symbol transitions: 123456789
        Confirmed symbol uses: 123456789

        LLM-Laufzeit: Median 123456789 ms (123456789 Messungen), zuletzt 123456789 ms.
        Letzte Vorhersage: Planung 123456789, Editor 123456789, Statistik 123456789, Kandidaten 123456789, Warteschlange 123456789, Modellstart/JNI/Rest 123456789, Kontext 123456789, Tokenberechnung 123456789, Auswahl 123456789, Anzeige 123456789 ms.
        Tokenberechnung: 123456789 Batches, 123456789 Tokens, 123456789 wiederverwendete und 123456789 verworfene Pfade.
        Kontext-Cache: 123456789 von 123456789 Tokens wiederverwendet.
        Input editor reads: 123456789 attempts, 123456789 completed editor queries, 123456789 cached snapshots; last 123456789 read timings: median 123456789 ms, max 123456789 ms.

        Timing samples, oldest first (milliseconds; final six columns are counts):
        sample,total,planning,editor,statistics,candidates,queue,model_start_jni_other,context,token_inference,selection,display,batches,tokens,reused_paths,pruned_paths,prompt_tokens,reused_context_tokens
        """;
    private static String component(String s){
        if(!s.isEmpty()){
            boolean numeric=true;
            for(int i=0;i<s.length();i++)if(s.charAt(i)<'0'||s.charAt(i)>'9'){numeric=false;break;}
            if(numeric)return NUMBER;
        }
        return s;
    }
    private static String context(String b,String a,String w){
        return component(TextContext.normalize(b))+SEP+component(TextContext.normalize(a))+SEP+
            component(TextContext.normalize(w));
    }
    private static String canonical(String key){
        int i=key.indexOf(SEP),j=i<0?-1:key.indexOf(SEP,i+1);
        if(i<0||j<0)return "";
        return context(key.substring(0,i),key.substring(i+1,j),key.substring(j+1));
    }
    private static boolean lexical(String word){
        return word.codePoints().anyMatch(Character::isLetter);
    }
    private static Map<Slot,Integer> slots(String template){
        Map<Slot,Integer> slots=new HashMap<>();
        // Newline boundaries are already sentence boundaries; process each
        // fixed line separately, avoiding a long quadratic template parse.
        for(String line:template.split("\n")){
          List<InsertedTextLearning.Use> words=new ArrayList<>();
          for(var use:InsertedTextLearning.uses("",line,false,Collections.emptyList()))
              if(!use.symbol())words.add(use);
          for(int i=0;i<words.size();i++){
            var u=words.get(i);String w=TextContext.normalize(u.word());
            if(!lexical(w)||u.previous().isEmpty())continue;
            String witness;
            if(!u.beforePrevious().isEmpty())
                witness=context(u.beforePrevious(),u.previous(),w);
            else if(i+1<words.size()){
                // The second word has no preceding trigram. Use the actual
                // next-word triple only when it contains that exact pair.
                var next=words.get(i+1);
                if(!TextContext.normalize(next.previous()).equals(w)||
                    !TextContext.normalize(next.beforePrevious()).equals(TextContext.normalize(u.previous())))
                    continue;
                witness=context(next.beforePrevious(),next.previous(),next.word());
            }else continue;
            // Do not infer the origin of a word from two arbitrary numbers.
            // At least two of the three observed fields must be literal.
            int wildcards=0;
            for(String part:witness.split(SEP,-1))if(part.equals(NUMBER))wildcards++;
            // The versioned report heading is the one distinctive
            // literal marker following two numeric version components.
            // It is still bounded by all independent report signatures.
            if(wildcards>1&&!(line.startsWith("KontextTastatur ")&&w.equals("leistungsdiagnose")))continue;
            slots.merge(new Slot(witness,w),1,Integer::sum);
          }
        }
        return slots;
    }
    private static final Map<Slot,Integer> SLOTS=buildSlots();
    private static Map<Slot,Integer> buildSlots(){
        Map<Slot,Integer> out=slots(TEMPLATE);
        // Earlier diagnostics had four trailing count columns and some used
        // the older table labels. Union their grammar, never add duplicate
        // occurrences simply because two versions share a field.
        for(var e:slots(TEMPLATE.replace("final six","final four")
                .replace(",prompt_tokens,reused_context_tokens","")).entrySet())
            out.merge(e.getKey(),e.getValue(),Math::max);
        return Collections.unmodifiableMap(out);
    }
    private static final Set<String> WITNESSES=buildWitnesses();
    private static Set<String> buildWitnesses(){
        Set<String> out=new HashSet<>(SIGNATURES);
        for(Slot slot:SLOTS.keySet())out.add(slot.context());
        return Collections.unmodifiableSet(out);
    }
    static boolean relevant(String b,String a,String w){
        return WITNESSES.contains(context(b,a,w));
    }
    /** Each slot is bounded by both the observed manual-source trigram
     * count and the minimum independent report-signature count. No exact
     * historical provenance is claimed. Only topic ranking uses this view. */
    static Map<String,Integer> estimate(Iterable<String> keys,ToIntFunction<String> manualCount){
        int reports=Integer.MAX_VALUE;
        for(String sig:SIGNATURES)reports=Math.min(reports,Math.max(0,manualCount.applyAsInt(sig)));
        if(reports<=0)return Collections.emptyMap();
        Map<String,Long> observed=new HashMap<>();
        for(String key:keys){
            int count=manualCount.applyAsInt(key);
            if(count<=0)continue;
            String k=canonical(key);
            if(WITNESSES.contains(k))observed.merge(k,(long)count,Long::sum);
        }
        Map<String,Integer> result=new HashMap<>();
        for(var entry:SLOTS.entrySet()){
            Slot slot=entry.getKey();
            long count=Math.min(observed.getOrDefault(slot.context(),0L),(long)reports*entry.getValue());
            if(count>0)result.merge(slot.word(),(int)Math.min(Integer.MAX_VALUE,count),
                (a,b)->(int)Math.min(Integer.MAX_VALUE,(long)a+b));
        }
        return Collections.unmodifiableMap(result);
    }
}
