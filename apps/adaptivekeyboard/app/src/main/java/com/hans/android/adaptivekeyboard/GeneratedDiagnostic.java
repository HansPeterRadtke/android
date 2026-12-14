package com.hans.android.adaptivekeyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Recognizes complete, machine-generated keyboard performance reports.
 * Ordinary pasted prose still learns. No keyword blacklist, no persistent
 * source text and no guesses about existing aggregate learning counts. */
final class GeneratedDiagnostic {
    private GeneratedDiagnostic(){}
    record Span(int start,int end){}
    private static final Pattern HEADER=Pattern.compile(
        "(?m)^KontextTastatur (?:[0-9]+\\.[0-9]+\\.[0-9]+|unbekannt) [–-] Leistungsdiagnose\\r?$");
    private static final String[] FIELDS={
        "Model: ","Prediction policy: ","Android API: ","CPU ABI: ",
        "Available logical processors: ","Inference threads: ","Model status: ",
        "Runtime: ","CPU kernel: ","Context chunk: ","Saved unique words: ",
        "Confirmed word uses: ","Manually typed uses: ","Selected suggestion uses: ",
        "Distinct independently typed words: ","Distinct selected-only words: ",
        "Saved word pairs: ","Saved word triples: ","Pair target uses (",
        "Triple target uses (","Saved distinct symbol runs: ","Saved symbol transitions: ",
        "Confirmed symbol uses: ","LLM-Laufzeit: ","Letzte Vorhersage: ",
        "Tokenberechnung: ","Kontext-Cache: ","Input editor reads: "
    };
    private static final String CSV_PREFIX=
        "sample,total,planning,editor,statistics,candidates,queue,model_start_jni_other,context,token_inference,selection,display,batches,tokens,reused_paths,pruned_paths";
    private static String line(String s,int start,int end){
        return end>start&&s.charAt(end-1)=='\r'?s.substring(start,end-1):s.substring(start,end);
    }
    private static int endOfLine(String s,int from){
        int next=s.indexOf('\n',from);
        return next<0?s.length():next;
    }
    private static int afterLine(String s,int end){return Math.min(s.length(),end+1);}
    private static boolean knownField(String s){
        if(s.isEmpty()||s.equals("Learning statistics unavailable"))return true;
        for(String field:FIELDS)if(s.startsWith(field))return true;
        return false;
    }
    private static boolean sample(String s,int columns,int number){
        String[] parts=s.split(",",-1);
        if(parts.length!=columns||!parts[0].equals(Integer.toString(number)))return false;
        for(String p:parts){
            if(p.isEmpty()||p.length()>20)return false;
            for(int i=0;i<p.length();i++)if(p.charAt(i)<'0'||p.charAt(i)>'9')return false;
        }
        return true;
    }
    /** Exact header, required independent fields and the actual timing table
     * delimit the generated block. A standalone word such as "tokens" or
     * incomplete diagnostic-like prose is never excluded. */
    static List<Span> spans(String s){
        if(s==null||s.isEmpty()||!s.contains("KontextTastatur "))return List.of();
        List<Span> result=new ArrayList<>();
        var matches=HEADER.matcher(s);
        int search=0;
        while(matches.find(search)){
            int start=matches.start();
            int pos=afterLine(s,endOfLine(s,start)),end=-1;
            boolean model=false,api=false,latency=false,timing=false;
            for(int i=0;i<64&&pos<s.length();i++){
                int e=endOfLine(s,pos);
                String value=line(s,pos,e);
                if(value.startsWith("Timing samples, oldest first (milliseconds; final ")){
                    timing=true;
                }else if(timing){
                    int columns=value.equals(CSV_PREFIX)?16:
                        value.equals(CSV_PREFIX+",prompt_tokens,reused_context_tokens")?18:0;
                    if(columns==0||!model||!api||!latency)break;
                    end=afterLine(s,e);
                    for(int row=1;row<=20&&end<s.length();row++){
                        int sampleEnd=endOfLine(s,end);
                        if(!sample(line(s,end,sampleEnd),columns,row))break;
                        end=afterLine(s,sampleEnd);
                    }
                    break;
                }else{
                    if(!knownField(value))break;
                    model|=value.startsWith("Model: ");
                    api|=value.startsWith("Android API: ");
                    latency|=value.startsWith("LLM-Laufzeit: ");
                }
                pos=afterLine(s,e);
            }
            if(end>=0){result.add(new Span(start,end));search=end;}
            else search=matches.end();
        }
        return List.copyOf(result);
    }
}
