package myapp.app;

import android.content.Context;
import android.util.AtomicFile;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/** App-private, non-backed-up, endpoint/conversation-scoped atomic storage.
 * A process-wide queue avoids concurrent Activity instances clobbering it.
 */
final class VoicePlaybackReceiptStore implements VoicePlaybackReceiptQueue.Store {
  private static final Map<String,VoicePlaybackReceiptQueue> queues = new HashMap<>();
  private final File base;
  private final AtomicFile file;

  private VoicePlaybackReceiptStore(File base) {
    this.base = base;
    this.file = new AtomicFile(base);
  }

  static synchronized VoicePlaybackReceiptQueue open(Context context, String endpoint, String conversation) {
    try {
      if (endpoint == null || endpoint.isEmpty() || conversation == null || conversation.isEmpty())
        throw new IOException("missing receipt scope");
      MessageDigest hash = MessageDigest.getInstance("SHA-256");
      byte[] digest = hash.digest((endpoint + "\0" + conversation).getBytes(StandardCharsets.UTF_8));
      StringBuilder name = new StringBuilder("voice-playback-");
      for (byte b : digest) name.append(String.format(java.util.Locale.ROOT,"%02x",b & 255));
      name.append(".journal");
      File base = new File(context.getNoBackupFilesDir(),name.toString());
      String key = base.getAbsolutePath();
      VoicePlaybackReceiptQueue prior = queues.get(key);
      if (prior != null) return prior;
      VoicePlaybackReceiptQueue queue =
          new VoicePlaybackReceiptQueue(VoicePlaybackReceiptQueue.DEFAULT_LIMIT,new VoicePlaybackReceiptStore(base));
      queues.put(key,queue);
      return queue;
    } catch (Exception failure) {
      return new VoicePlaybackReceiptQueue(VoicePlaybackReceiptQueue.DEFAULT_LIMIT,
          new VoicePlaybackReceiptQueue.Store() {
            public String read() throws IOException { throw new IOException("receipt scope unavailable"); }
            public void write(String data) throws IOException { throw new IOException("receipt scope unavailable"); }
          });
    }
  }

  @Override public String read() throws IOException {
    try (FileInputStream input = file.openRead()) {
      ByteArrayOutputStream result = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int count;
      while ((count=input.read(buffer)) != -1) {
        if (result.size()+count > VoicePlaybackReceiptQueue.MAX_JOURNAL_CHARS)
          throw new IOException("receipt journal too large");
        result.write(buffer,0,count);
      }
      byte[] raw=result.toByteArray();
      // Journal format is ASCII only. Do not silently decode invalid bytes.
      for (byte b : raw) if ((b & 255)>127) throw new IOException("invalid journal encoding");
      return new String(raw,StandardCharsets.US_ASCII);
    } catch (FileNotFoundException absent) {
      if (!base.exists() && !new File(base.getPath()+".bak").exists()
          && !new File(base.getPath()+".new").exists()) return null;
      throw absent;
    }
  }

  @Override public void write(String snapshot) throws IOException {
    FileOutputStream output = file.startWrite();
    boolean finished = false;
    try {
      output.write(snapshot.getBytes(StandardCharsets.US_ASCII));
      output.flush();
      output.getFD().sync();
      file.finishWrite(output);
      finished = true;
      if (!snapshot.equals(read())) throw new IOException("receipt journal readback mismatch");
    } finally {
      if (!finished) file.failWrite(output);
    }
  }
}
