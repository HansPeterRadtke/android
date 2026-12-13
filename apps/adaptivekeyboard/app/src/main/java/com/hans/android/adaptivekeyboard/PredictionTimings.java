package com.hans.android.adaptivekeyboard;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Locale;

/** Local, bounded numeric diagnostics only. No words, prompts, or editor IDs. */
final class PredictionTimings {
    private static final int CAPACITY=20;
    private static final ArrayDeque<Sample> samples=new ArrayDeque<>(CAPACITY);
    private static final int EDIT_CAPACITY=80;
    private static final ArrayDeque<Long> editReads=new ArrayDeque<>(EDIT_CAPACITY);
    private static long editReadCalls,editCacheHits,editReadAttempts;
    private PredictionTimings(){}
    static synchronized void recordEditRead(long elapsed,int calls){
        if(editReads.size()>=EDIT_CAPACITY)editReads.removeFirst();
        editReads.addLast(Math.max(0,elapsed));
        editReadAttempts++;editReadCalls+=Math.max(0,calls);
    }
    static synchronized void recordEditCacheHit(){editCacheHits++;}
    static synchronized String editorReport(){
        long[] times=new long[editReads.size()];
        int i=0;for(long duration:editReads)times[i++]=duration;
        Arrays.sort(times);
        long median=times.length==0?0:times[times.length/2];
        long maximum=times.length==0?0:times[times.length-1];
        return String.format(Locale.ROOT,
            "Input editor reads: %d attempts, %d completed editor queries, %d cached snapshots; last %d read timings: median %d ms, max %d ms.",
            editReadAttempts,editReadCalls,editCacheHits,times.length,ms(median),ms(maximum));
    }
    static final class Sample {
        final long totalNs;
        final long[] stages;
        final long batches,branchTokens,cacheHits,pruned,promptTokens,reusedContextTokens;
        Sample(long requested,long started,long editor,long ranked,long prepared,
               long inferenceStart,long inferenceEnd,long displayed,long[] nativeMetrics){
            totalNs=duration(requested,displayed);
            long context=nativeMetrics[0], selection=nativeMetrics[1]+nativeMetrics[3], decoding=nativeMetrics[2];
            stages=new long[]{
                duration(requested,started), Math.max(0,editor),
                duration(started+editor,ranked), duration(ranked,prepared),
                duration(prepared,inferenceStart),
                Math.max(0,duration(inferenceStart,inferenceEnd)-context-selection-decoding),
                context,decoding,selection,duration(inferenceEnd,displayed)
            };
            promptTokens=nativeMetrics[5];reusedContextTokens=nativeMetrics[6];
            batches=nativeMetrics[7];branchTokens=nativeMetrics[8];
            cacheHits=nativeMetrics[9];pruned=nativeMetrics[10];
        }
    }
    private static long duration(long a,long b){return Math.max(0,b-a);}
    private static long ms(long ns){return Math.round(ns/1_000_000.0);}
    static synchronized void record(Sample sample){
        if(samples.size()>=CAPACITY)samples.removeFirst();
        samples.addLast(sample);
    }
    static synchronized void clear(){
        samples.clear();editReads.clear();editReadCalls=0;editCacheHits=0;editReadAttempts=0;
    }
    static synchronized String summary(){
        if(samples.isEmpty())return "LLM-Laufzeit: Noch keine angezeigte Vorhersage gemessen.";
        Sample last=samples.getLast();
        long[] totals=new long[samples.size()];
        int i=0;for(Sample s:samples)totals[i++]=s.totalNs;
        Arrays.sort(totals);
        long median=totals.length%2==0?totals[totals.length/2-1]/2+totals[totals.length/2]/2:totals[totals.length/2];
        long[] t=last.stages;
        return String.format(Locale.GERMAN,
            "LLM-Laufzeit: Median %d ms (%d Messungen), zuletzt %d ms.\n"+
            "Letzte Vorhersage: Planung %d, Editor %d, Statistik %d, Kandidaten %d, Warteschlange %d, Modellstart/JNI/Rest %d, Kontext %d, Tokenberechnung %d, Auswahl %d, Anzeige %d ms.\n"+
            "Tokenberechnung: %d Batches, %d Tokens, %d wiederverwendete und %d verworfene Pfade.\n"+
            "Kontext-Cache: %d von %d Tokens wiederverwendet.",
            ms(median),samples.size(),ms(last.totalNs),ms(t[0]),ms(t[1]),ms(t[2]),ms(t[3]),ms(t[4]),ms(t[5]),
            ms(t[6]),ms(t[7]),ms(t[8]),ms(t[9]),last.batches,last.branchTokens,last.cacheHits,last.pruned,last.reusedContextTokens,last.promptTokens);
    }
    /** Atomic, text-free snapshot of all retained timing samples. */
    static synchronized String debugReport(){
        StringBuilder out=new StringBuilder(summary());
        out.append("\n").append(editorReport());
        out.append("\n\nTiming samples, oldest first (milliseconds; final six columns are counts):\n");
        out.append("sample,total,planning,editor,statistics,candidates,queue,model_start_jni_other,context,token_inference,selection,display,batches,tokens,reused_paths,pruned_paths,prompt_tokens,reused_context_tokens\n");
        int number=0;
        for(Sample sample:samples){
            out.append(++number).append(',').append(ms(sample.totalNs));
            for(long stage:sample.stages)out.append(',').append(ms(stage));
            out.append(',').append(sample.batches).append(',').append(sample.branchTokens)
                .append(',').append(sample.cacheHits).append(',').append(sample.pruned)
                .append(',').append(sample.promptTokens).append(',').append(sample.reusedContextTokens);
            out.append('\n');
        }
        return out.toString();
    }
}
