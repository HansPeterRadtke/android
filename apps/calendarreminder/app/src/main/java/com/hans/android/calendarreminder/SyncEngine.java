package com.hans.android.calendarreminder;

import android.content.Context;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Sole network/cache/notification-schedule transaction coordinator.
 * Foreground, JobScheduler and bounded alarm-triggered fetches must not race.
 */
final class SyncEngine {
    private static final ReentrantLock MUTEX = new ReentrantLock();

    static String run(Context context) {
        MUTEX.lock();
        try { return perform(context, 10000, 16000); }
        finally { MUTEX.unlock(); }
    }

    /** Keep the Android alarm receiver under its background execution deadline. */
    static String tryFastRun(Context context) {
        if (!MUTEX.tryLock()) return "Synchronization already in progress";
        try { return perform(context, 2200, 3700); }
        finally { MUTEX.unlock(); }
    }

    private static String perform(Context context, int connectTimeout, int readTimeout) {
        CalendarStore store=new CalendarStore(context);
        if(store.pendingEnrollment()!=null) {
            String enrollment=EnrollmentController.advance(context,connectTimeout,readTimeout);
            if(!"Device approved.".equals(enrollment)) return enrollment;
        }
        if(!store.configured()) return "Connect to Raspi in Settings.";
        HttpURLConnection http=null;
        try {
            URL url=new URL(store.server()+"/mobile-calendar/v1/events");
            if(!"https".equals(url.getProtocol()))
                throw new IOException("HTTPS connection required");
            http=(HttpURLConnection)url.openConnection();
            http.setInstanceFollowRedirects(false);
            http.setConnectTimeout(connectTimeout);
            http.setReadTimeout(readTimeout);
            http.setRequestMethod("GET");
            http.setRequestProperty("Accept","application/json");
            http.setRequestProperty("Authorization","Bearer "+store.token());
            http.setRequestProperty("Cache-Control","no-store");
            int status=http.getResponseCode();
            if(status==401) throw new IOException("Pairing token rejected. Check Settings.");
            if(status!=200) throw new IOException("Raspi returned HTTP "+status);
            if(http.getContentLengthLong()>6*1024*1024)
                throw new IOException("Response too large");
            byte[] content;
            try(InputStream in=http.getInputStream()) {
                content=CalendarStore.readAll(in,6*1024*1024);
            }
            JSONObject response=new JSONObject(new String(content,StandardCharsets.UTF_8));
            String revision=response.optString("revision","");
            if(revision.matches("[a-f0-9]{64}") && revision.equals(store.lastRevision()) &&
                    store.lastSuccessMs()>0 && store.hasSnapshot()) {
                // Avoid rewriting all local alarms on every frequent unchanged check.
                store.recordUnchangedCheck(response);
                return "Checked Raspi: no appointment changes";
            }
            List<CalendarEvent> previous=store.events();
            // Parse and validate the full authoritative snapshot before replacing cache.
            store.replaceSnapshot(response);
            List<CalendarEvent> next=store.events();
            int scheduled=ReminderScheduler.reschedule(context,previous,next);
            return "Synced "+next.size()+" appointments; "+scheduled+" reminders scheduled";
        } catch(Exception ex) {
            String reason=ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage();
            if(reason.length()>180) reason=reason.substring(0,180);
            store.markError(reason);
            return "Sync failed: "+reason;
        } finally {
            if(http!=null) http.disconnect();
        }
    }
}
