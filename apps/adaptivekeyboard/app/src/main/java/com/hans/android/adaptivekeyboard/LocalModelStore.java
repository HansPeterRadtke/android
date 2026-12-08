package com.hans.android.adaptivekeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only the immutable public weight artifact is downloaded. No text, word
 * history, identifiers, API key or authentication is sent by this component.
 * The private partial file survives process death; only a verified file is
 * ever published to the native runtime. A single worker owns all file writes.
 */
final class LocalModelStore {
    // Restore the exact verified model used by the original 0.34 release.
    // The later LFM weight file and partial download are not touched.
    static final long SIZE = 291543968L;
    static final String DISPLAY_NAME = "Gemma 3 270M";
    static final String DIRECTORY = "gemma-model-v1";
    static final String PAUSE_KEY = "gemma_download_paused";
    static final String MODEL_PAGE = "https://huggingface.co/gguf-org/gemma-3-270m-gguf";
    static final String LICENSE_URL = "https://ai.google.dev/gemma/terms";
    static final String SHA256 = "3ddca8deeb2336bfc70ce19c78b8b159e707edd94b7f32e108bf3caad7abc278";
    static final String MODEL_URL = MODEL_PAGE+"/resolve/"
        +"a00e873da73d7eaf9e31c5465f5ded90e3d6e903/gemma-3-270m-q8_0.gguf";
    static final String NAME = "gemma-3-270m-q8_0.gguf";
    private static final Pattern RANGE = Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+)");
    private static LocalModelStore singleton;
    private final SharedPreferences settings;
    private final File directory, model, partial;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r -> {
        Thread t=new Thread(r,"keyboard-local-model-download"); t.setDaemon(true);return t;
    });
    private final CopyOnWriteArrayList<Runnable> listeners=new CopyOnWriteArrayList<>();
    private volatile boolean busy, ready, paused;
    private volatile long received;
    private volatile String phase="Noch nicht geladen";
    private volatile HttpURLConnection connection;
    static synchronized LocalModelStore get(Context c) {
        if(singleton==null)singleton=new LocalModelStore(c.getApplicationContext());
        return singleton;
    }
    private LocalModelStore(Context c) {
        settings=c.getSharedPreferences("keyboard_settings",0);
        directory=new File(c.getNoBackupFilesDir(),DIRECTORY);
        model=new File(directory,NAME);
        partial=new File(directory,NAME+".part");
        paused=settings.getBoolean(PAUSE_KEY,false);
        received=partial.length();
    }
    File file() {return ready&&model.isFile()&&model.length()==SIZE?model:null;}
    boolean isReady(){return file()!=null;}
    String status() {
        if(isReady())return DISPLAY_NAME+": geprüft, offline verfügbar";
        if(paused)return String.format(Locale.GERMAN,"Download pausiert · %.1f / %.1f MB",received/1e6,SIZE/1e6);
        return String.format(Locale.GERMAN,"%s · %.1f / %.1f MB",phase,received/1e6,SIZE/1e6);
    }
    boolean isPaused(){return paused;}
    boolean isBusy(){return busy;}
    void addReadyListener(Runnable callback){listeners.add(callback);}
    void removeReadyListener(Runnable callback){listeners.remove(callback);}
    void pause(){
        if(isReady())return;
        paused=true;settings.edit().putBoolean(PAUSE_KEY,true).apply();
        HttpURLConnection c=connection;if(c!=null)c.disconnect();
    }
    void resume(){
        paused=false;settings.edit().putBoolean(PAUSE_KEY,false).apply();
        ensure();
    }
    synchronized void ensure(){
        if(busy||isReady())return;
        // An existing complete file is verified even when a previous transfer
        // was paused. A disabled model never starts a new network transfer.
        if(!model.isFile()&&(paused||!settings.getBoolean("neural_predictions",true)))return;
        busy=true;
        worker.execute(()->{
            try{
                if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("model directory unavailable");
                if(model.isFile()){
                    phase="Prüfe vorhandenes Modell";
                    received=model.length();
                    if(verify(model)){publishReady();return;}
                    if(!model.delete())throw new IOException("invalid model cannot be removed");
                    received=partial.length();
                }
                if(paused||!settings.getBoolean("neural_predictions",true))return;
                if(partial.length()>SIZE&&!partial.delete())throw new IOException("oversized partial");
                received=partial.length();
                if(directory.getUsableSpace()<SIZE-received+32L*1024*1024){
                    phase="Nicht genug Speicherplatz";return;
                }
                for(int attempt=0;attempt<3&&!paused;attempt++){
                    try{
                        while(partial.length()<SIZE&&!paused)transfer();
                        if(paused)return;
                        phase="Prüfe SHA-256";
                        if(!verify(partial)){
                            if(!partial.delete())throw new IOException("invalid partial cannot be removed");
                            received=0;phase="Prüfsumme falsch – erneut versuchen";
                            return;
                        }
                        Files.move(partial.toPath(),model.toPath(),StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                        publishReady();return;
                    }catch(IOException error){
                        if(paused)return;
                        phase="Download unterbrochen – Wiederholung";
                        if(attempt==2){phase="Download fehlgeschlagen – erneut versuchen";return;}
                        try{Thread.sleep(1500L*(attempt+1));}catch(InterruptedException e){Thread.currentThread().interrupt();return;}
                    }
                }
            }catch(Exception error){phase="Modell nicht verfügbar – erneut versuchen";
                Log.w("KeyboardLocalModel","Model verification/download failed: "+error.getClass().getSimpleName());}
            finally{connection=null;busy=false;}
        });
    }
    private void publishReady(){
        received=SIZE;phase="Modell geprüft";ready=true;
        Log.i("KeyboardLocalModel","Verified "+DISPLAY_NAME+" model ready");
        for(Runnable r:listeners)try{r.run();}catch(RuntimeException ignored){}
    }
    static boolean trustedHost(String host){
        if(host==null)return false;
        String s=host.toLowerCase(Locale.ROOT);
        return s.equals("huggingface.co")||s.endsWith(".huggingface.co")||s.equals("hf.co")||s.endsWith(".hf.co");
    }
    static long rangeEnd(String value,long start,long total) throws IOException {
        Matcher m=RANGE.matcher(value==null?"":value);
        if(!m.matches())throw new IOException("invalid content range");
        try {
            long s=Long.parseLong(m.group(1)),e=Long.parseLong(m.group(2)),t=Long.parseLong(m.group(3));
            if(s!=start||t!=total||e<s||e>=t)throw new IOException("unexpected range");
            return e;
        }catch(NumberFormatException e){throw new IOException("invalid range number",e);}
    }
    private HttpURLConnection connect(long offset)throws IOException{
        URL url=new URL(MODEL_URL);
        for(int hops=0;hops<6;hops++){
            if(!"https".equals(url.getProtocol())||!trustedHost(url.getHost())||
               url.getUserInfo()!=null||(url.getPort()!=-1&&url.getPort()!=443))
                throw new IOException("untrusted redirect");
            HttpURLConnection c=(HttpURLConnection)url.openConnection();
            connection=c;c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(20000);
            c.setRequestProperty("Accept-Encoding","identity");
            c.setRequestProperty("User-Agent","KontextTastatur/0.47 Gemma model downloader");
            if(offset>0)c.setRequestProperty("Range","bytes="+offset+"-");
            if(paused){c.disconnect();throw new IOException("paused");}
            int status;
            try{status=c.getResponseCode();}catch(IOException e){c.disconnect();throw e;}
            if(status==301||status==302||status==303||status==307||status==308){
                String target=c.getHeaderField("Location");c.disconnect();
                if(target==null)throw new IOException("missing redirect");
                url=new URL(url,target);continue;
            }
            if(status!=200&&status!=206){c.disconnect();throw new IOException("HTTP "+status);}
            return c;
        }
        throw new IOException("too many redirects");
    }
    private void transfer()throws IOException{
        long offset=partial.length();received=offset;phase="Lade "+DISPLAY_NAME;
        HttpURLConnection c=connect(offset);
        try{
            int status=c.getResponseCode();long end;
            if(status==206){end=rangeEnd(c.getHeaderField("Content-Range"),offset,SIZE);}
            else{offset=0;end=SIZE-1;} // Server ignored Range: safely restart.
            long expected=end-offset+1;
            long declared=c.getContentLengthLong();
            if(declared>=0&&declared!=expected)throw new IOException("unexpected content length");
            try(InputStream in=new BufferedInputStream(c.getInputStream(),65536);
                RandomAccessFile out=new RandomAccessFile(partial,"rw")){
                out.setLength(offset);out.seek(offset);
                byte[] buffer=new byte[65536];long pos=offset;
                while(pos<=end&&!paused){
                    int n=in.read(buffer,0,(int)Math.min(buffer.length,end-pos+1));
                    if(n<0)throw new EOFException("partial response");
                    if(n==0)continue;
                    out.write(buffer,0,n);pos+=n;received=pos;
                }
                out.getFD().sync();
                if(!paused&&pos!=end+1)throw new IOException("incomplete range");
            }
        }finally{connection=null;c.disconnect();}
    }
    static boolean verify(File f)throws IOException{
        if(!f.isFile()||f.length()!=SIZE)return false;
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=new BufferedInputStream(new FileInputStream(f),131072)){
                byte[] buf=new byte[131072];int n;while((n=in.read(buf))!=-1)digest.update(buf,0,n);
            }
            StringBuilder s=new StringBuilder(64);
            for(byte b:digest.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));
            return SHA256.contentEquals(s);
        }catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
    }
}
