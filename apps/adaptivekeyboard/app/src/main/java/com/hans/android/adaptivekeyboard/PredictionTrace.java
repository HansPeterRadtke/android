package com.hans.android.adaptivekeyboard;

import java.util.*;

/** Opt-in, bounded, in-memory trace of the app's isolated test editor.
 * No disk, logcat, network or ordinary-editor text collection. The caller
 * must prove the current field is the app-owned isolated test field. */
final class PredictionTrace {
    private static final int LIMIT=24;
    private static final Deque<Entry> entries=new ArrayDeque<>();
    private static long generation;
    private static boolean active;
    private PredictionTrace(){}
    private static final class Entry {
        final int revision;
        final String detail;
        String tap="";
        Entry(int revision,String detail){this.revision=revision;this.detail=detail;}
    }
    static synchronized void begin(){entries.clear();++generation;active=true;}
    static synchronized void clear(){entries.clear();++generation;active=false;}
    static synchronized long ticket(boolean allowedField){return active&&allowedField?generation:-1;}
    private static boolean accepts(long ticket){return active&&ticket>=0&&ticket==generation;}
    private static String quoted(String value){
        String s=value==null?"":value;
        if(s.length()>1800)s=s.substring(0,1800)+"…";
        return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\r","\\r").replace("\n","\\n").replace("\t","\\t")+"\"";
    }
    static synchronized void record(long ticket,int revision,String mode,
        GemmaPrompt.Request actual,List<String> upper,
        List<GemmaPrompt.ScoredWord> raw,List<String> lower,List<String> visible,long[] metrics){
        if(!accepts(ticket))return;
        StringBuilder b=new StringBuilder("Policy: ").append(mode)
            .append("\nCompleted: ").append(quoted(actual.completed))
            .append("\nTyped prefix: ").append(quoted(actual.fragment))
            .append("\nActual model input: ").append(quoted(actual.prompt))
            .append("\nCandidate words: ").append(actual.candidates)
            .append("\nStatistics ranked: ").append(upper)
            .append("\nObserved candidate counts (confirmed/selected/pair/exact triple/recent share): ");
        for(GemmaPrompt.Evidence item:actual.evidence)b.append(quoted(item.word)).append('=')
            .append(item.typed).append('/').append(item.selected).append('/').append(item.pair)
            .append('/').append(item.triple).append('/')
            .append(String.format(Locale.ROOT,"%.4f",item.recent)).append("; ");
        b.append("\nModel scores: ");
        for(GemmaPrompt.ScoredWord w:raw)b.append(quoted(w.word)).append('=')
            .append(String.format(Locale.ROOT,"%.4f",w.logProbability)).append("; ");
        b.append("\nModel ranked: ").append(lower).append("\nDisplayed positions: ").append(visible);
        b.append("\nContext tokens/reused: ").append(metrics.length>6?metrics[5]:0)
            .append('/').append(metrics.length>6?metrics[6]:0);
        if(entries.size()>=LIMIT)entries.removeFirst();
        entries.addLast(new Entry(revision,b.toString()));
    }
    static synchronized void tap(long ticket,int revision,int position,String word){
        if(!accepts(ticket))return;
        Iterator<Entry> it=entries.descendingIterator();
        while(it.hasNext()){
            Entry entry=it.next();
            if(entry.revision==revision){entry.tap="\nTapped position "+position+": "+quoted(word);return;}
        }
        // The statistical row can be tapped before neural results arrive.
        if(entries.size()>=LIMIT)entries.removeFirst();
        entries.addLast(new Entry(revision,"Tapped position "+position+" before neural result: "+quoted(word)));
    }
    static synchronized String stopAndReport(){
        active=false;++generation;
        StringBuilder b=new StringBuilder("KontextTastatur isolated quality test\n")
            .append("Only explicitly recorded test-editor predictions; taps are not proof of successful insertion.\n")
            .append("Contains test text and relevant personal candidates. No full history export.\n")
            .append("Captured records: ").append(entries.size()).append('\n');
        int n=0;
        for(Entry entry:entries)b.append("\nSample ").append(++n).append('\n')
            .append(entry.detail).append(entry.tap).append('\n');
        return b.toString();
    }
}
