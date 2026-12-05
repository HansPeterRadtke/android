package com.hans.android.calendarreminder;

import android.content.Context;
import android.content.Intent;
import org.json.JSONObject;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Long-poll Raspi only while the Activity is visible.
 * No Android Service and no ongoing notification are used.
 */
final class VisibleCalendarWatcher {
    static final String ACTION_SYNC_COMPLETE="com.hans.android.calendarreminder.SYNC_COMPLETE";

    private final Context app;
    private final AtomicInteger generation=new AtomicInteger();
    private volatile boolean started;
    private volatile HttpURLConnection pending;
    private volatile Thread worker;

    VisibleCalendarWatcher(Context context) {
        app=context.getApplicationContext();
    }

    synchronized void start() {
        if(started) return;
        CalendarStore store=new CalendarStore(app);
        if(!store.configured() || !store.liveEnabled()) return;
        started=true;
        int id=generation.incrementAndGet();
        worker=new Thread(()->watchLoop(id),"raspi-calendar-visible-watch");
        worker.setDaemon(true);
        worker.start();
    }

    synchronized void stop() {
        started=false;
        generation.incrementAndGet();
        HttpURLConnection call=pending;
        if(call!=null) call.disconnect();
        Thread thread=worker;
        if(thread!=null) thread.interrupt();
        new CalendarStore(app).setLiveStatus("Background checks scheduled; Android may delay them");
    }

    private boolean active(int id) {
        return started && generation.get()==id;
    }

    private void refreshAndNotify(CalendarStore store,int id) throws Exception {
        String result=SyncEngine.run(app);
        if(result.startsWith("Sync failed:") || result.startsWith("Connect "))
            throw new java.io.IOException(result);
        if(active(id)) {
            store.setLiveStatus("Connected; watching Raspi while open");
            app.sendBroadcast(new Intent(ACTION_SYNC_COMPLETE)
                .setPackage(app.getPackageName())
                .putExtra("changed",result.startsWith("Synced ")));
        }
    }

    private void watchLoop(int id) {
        CalendarStore store=new CalendarStore(app);
        long retryMillis=1000;
        boolean first=true;
        while(active(id) && store.configured() && store.liveEnabled()) {
            HttpURLConnection connection=null;
            try {
                String revision=store.lastRevision();
                if(first || !revision.matches("[a-f0-9]{64}")) {
                    refreshAndNotify(store,id);
                    first=false;
                    revision=store.lastRevision();
                }
                if(!active(id)) break;
                if(!revision.matches("[a-f0-9]{64}"))
                    throw new java.io.IOException("Calendar revision unavailable");

                // A short bounded long-poll uses the existing authenticated
                // Raspi change stream without creating a foreground service.
                URL url=new URL(store.server()+"/mobile-calendar/v1/watch?since="+revision+"&wait=18");
                connection=(HttpURLConnection)url.openConnection();
                pending=connection;
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(4500);
                connection.setReadTimeout(26000);
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Accept","application/json");
                connection.setRequestProperty("Authorization","Bearer "+store.token());
                connection.setRequestProperty("Cache-Control","no-store");
                int status=connection.getResponseCode();
                if(status!=200)
                    throw new java.io.IOException(status==401?
                        "Pairing was rejected":"Raspi watch HTTP "+status);
                byte[] raw;
                try(InputStream in=connection.getInputStream()) {
                    raw=CalendarStore.readAll(in,4096);
                }
                JSONObject change=new JSONObject(new String(raw,StandardCharsets.UTF_8));
                if(!change.has("changed") ||
                    !change.optString("revision","").matches("[a-f0-9]{64}"))
                    throw new java.io.IOException("Invalid revision response");
                if(!active(id)) break;
                if(change.optBoolean("changed")) refreshAndNotify(store,id);
                else store.setLiveStatus("Connected; watching Raspi while open");
                retryMillis=1000;
            } catch(Exception error) {
                if(!active(id)) break;
                store.setLiveStatus("Live update interrupted; reconnecting");
                try { Thread.sleep(retryMillis); }
                catch(InterruptedException ignored) { Thread.currentThread().interrupt(); break; }
                retryMillis=Math.min(retryMillis*2,30000L);
                first=true;
            } finally {
                if(connection!=null) connection.disconnect();
                if(pending==connection) pending=null;
            }
        }
    }
}
