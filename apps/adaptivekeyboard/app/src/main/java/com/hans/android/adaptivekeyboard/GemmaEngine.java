package com.hans.android.adaptivekeyboard;

import android.util.Log;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Thread-confined native GGUF engine (legacy class/JNI name retained for benchmark compatibility). The model stays mapped across keystrokes.
 * No cloud inference, no prompt logging, no model-generated learning events. */
final class GemmaEngine implements AutoCloseable {
    private long handle;
    private boolean failed;
    private long editorEpoch=-1;
    private long[] lastMetrics=new long[11];
    private int optimization=2;
    static final int PREFILL_CHUNK=32;
    private int prefillChunk=PREFILL_CHUNK;
    void prefillChunk(int n){
        prefillChunk=Math.max(8,Math.min(128,n));
        if(handle!=0){nativeConfigurePrefill(handle,prefillChunk);editorEpoch=-1;}
    }
    void optimization(int mode){
        optimization=mode;
        if(handle!=0){nativeConfigure(handle,mode);editorEpoch=-1;}
    }
    long[] metrics(){return lastMetrics.clone();}
    static volatile String runtimeStatus="Noch nicht gestartet";
    static volatile String runtimeVariant="Not loaded";
    private static native boolean nativeArmDotprod();
    private static boolean loadLibrary(){
        // Compile the accelerated kernel separately; never load it before
        // the kernel's process-wide hardware capability confirms ASIMDDP.
        // On unsupported devices or a library-load error, retain the
        // original generic ARM64 / x86_64 runtime.
        String arch=System.getProperty("os.arch","");
        if("aarch64".equals(arch)||"arm64".equals(arch)){
            try{
                System.loadLibrary("kontextfeatures");
                if(nativeArmDotprod()){
                    System.loadLibrary("kontextgemma_dotprod");
                    runtimeVariant="ARM64 DotProd";
                    return true;
                }
            }catch(UnsatisfiedLinkError|SecurityException ex){
                Log.w("KeyboardLocalModel","ARM acceleration unavailable; using generic runtime");
            }
        }
        try{
            System.loadLibrary("kontextgemma");
            runtimeVariant="Generic "+arch;
            return true;
        }catch(UnsatisfiedLinkError|SecurityException e){
            runtimeVariant="Unavailable";
            Log.w("KeyboardLocalModel","Native runtime unavailable");return false;
        }
    }
    private static final class Runtime {static final boolean AVAILABLE=loadLibrary();}
    private static byte[] utf8(String value){return value.getBytes(StandardCharsets.UTF_8);}
    boolean ready(File file){
        if(file==null||failed||!Runtime.AVAILABLE)return false;
        if(handle!=0)return true;
        try{
            long t=System.nanoTime();
            handle=nativeOpen(utf8(file.getAbsolutePath()),Math.min(3,java.lang.Runtime.getRuntime().availableProcessors()));
            failed=handle==0;
            if(!failed){nativeConfigure(handle,optimization);nativeConfigurePrefill(handle,prefillChunk);}
            runtimeStatus=failed?"Laufzeit nicht verfügbar":"Lokale Laufzeit bereit";
            if(!failed)Log.i("KeyboardLocalModel","Local runtime loaded "+file.getName()+" in "+((System.nanoTime()-t)/1000000)+" ms");
            return !failed;
        }catch(RuntimeException|LinkageError e){failed=true;return false;}
    }
    List<GemmaPrompt.ScoredWord> predict(File file,GemmaPrompt.Request request,int count,
                                         long epoch,List<String> confirmed){
        return predict(file,request,count,epoch,confirmed,null);
    }
    List<GemmaPrompt.ScoredWord> predict(File file,GemmaPrompt.Request request,int count,
                                         long epoch,List<String> confirmed,java.util.function.BooleanSupplier current){
        return predictInternal(file,request,count,epoch,confirmed,current,false);
    }
    List<GemmaPrompt.ScoredWord> predictAuthored(File file,GemmaPrompt.Request request,int count,
                                         long epoch,List<String> confirmed,java.util.function.BooleanSupplier current){
        return predictInternal(file,request,count,epoch,confirmed,current,true);
    }
    private List<GemmaPrompt.ScoredWord> predictInternal(File file,GemmaPrompt.Request request,int count,
                                         long epoch,List<String> confirmed,java.util.function.BooleanSupplier current,
                                         boolean retainSupplied){
        lastMetrics=new long[11];
        if(current!=null&&!current.getAsBoolean())return Collections.emptyList();
        if(!ready(file)||(current!=null&&!current.getAsBoolean()))return Collections.emptyList();
        try{
            if(editorEpoch!=epoch){clear();editorEpoch=epoch;}
            java.util.Set<String> already=new java.util.HashSet<>();
            for(String word:confirmed)already.add(TextContext.normalize(word));
            List<String> scoring=new ArrayList<>();
            for(String word:request.candidates)if(!already.contains(TextContext.normalize(word)))scoring.add(word);
            byte[][] choices=new byte[scoring.size()][];
            for(int i=0;i<choices.length;i++)choices[i]=utf8(scoring.get(i));
            byte[][] raw;
            if(request.allowSymbols||retainSupplied){
                List<String> marks=new ArrayList<>();
                for(String mark:request.symbolCandidates)if(!already.contains(TextContext.normalize(mark)))marks.add(mark);
                byte[][] encodedMarks=new byte[marks.size()][];
                for(int i=0;i<encodedMarks.length;i++)encodedMarks[i]=utf8(marks.get(i));
                if(retainSupplied)
                    raw=nativePredictAuthored(handle,utf8(request.prompt),utf8(request.fragment),choices,
                        utf8(request.symbolPrefix),encodedMarks,count,request.allowSymbols,current==null?()->true:current);
                else raw=nativePredictTokens(handle,utf8(request.prompt),utf8(request.fragment),choices,
                    utf8(request.symbolPrefix),encodedMarks,count,current==null?()->true:current);
            }else raw=current==null?
                nativePredict(handle,utf8(request.prompt),utf8(request.fragment),choices,count):
                nativePredictCancelable(handle,utf8(request.prompt),utf8(request.fragment),choices,count,current);
            lastMetrics=nativeMetrics(handle);
            List<GemmaPrompt.ScoredWord> result=new ArrayList<>();
            if(raw==null)return result;
            for(byte[] b:raw){
                String s=new String(b,StandardCharsets.UTF_8);int split=s.lastIndexOf('\t');
                if(split<=0)continue;
                String word=s.substring(0,split);double score=Double.parseDouble(s.substring(split+1));
                if((PersonalNextWords.valid(word)||(request.allowSymbols&&TokenHistory.isSymbol(word)))&&Double.isFinite(score))
                    result.add(new GemmaPrompt.ScoredWord(word,score));
            }
            return result;
        }catch(RuntimeException|LinkageError e){Log.w("KeyboardLocalModel","Inference unavailable");close();failed=true;return Collections.emptyList();}
    }
    void clear(){if(handle!=0)nativeClear(handle);editorEpoch=-1;}
    @Override public void close(){if(handle!=0){nativeClose(handle);handle=0;}editorEpoch=-1;failed=false;runtimeStatus="Noch nicht gestartet";}
    private static native byte[][] nativePredictAuthored(long handle,byte[] prompt,byte[] fragment,byte[][] candidates,byte[] symbolPrefix,byte[][] marks,int limit,boolean allowSymbols,java.util.function.BooleanSupplier current);
    private static native byte[][] nativePredictTokens(long handle,byte[] prompt,byte[] fragment,byte[][] candidates,byte[] symbolPrefix,byte[][] marks,int limit,java.util.function.BooleanSupplier current);
    private static native byte[][] nativePredictCancelable(long handle,byte[] prompt,byte[] fragment,byte[][] candidates,int limit,java.util.function.BooleanSupplier current);
    private static native void nativeConfigurePrefill(long handle,int chunk);
    private static native void nativeConfigure(long handle,int mode);
    private static native long[] nativeMetrics(long handle);
    private static native long nativeOpen(byte[] path,int threads);
    private static native byte[][] nativePredict(long handle,byte[] prompt,byte[] fragment,byte[][] candidates,int limit);
    private static native void nativeClear(long handle);
    private static native void nativeClose(long handle);
}
