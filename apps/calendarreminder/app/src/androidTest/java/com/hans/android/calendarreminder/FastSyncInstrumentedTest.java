package com.hans.android.calendarreminder;

import android.Manifest;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.Assume;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class FastSyncInstrumentedTest {
    private Context target;
    private CalendarStore store;

    @Before public void setup() {
        target=InstrumentationRegistry.getInstrumentation().getTargetContext();
        target.getSharedPreferences(CalendarStore.PREFS,Context.MODE_PRIVATE).edit().clear().commit();
        new File(target.getFilesDir(),"raspi_calendar_cache.json").delete();
        new File(target.getFilesDir(),"raspi_notified_history.json").delete();
        target.getSystemService(NotificationManager.class).cancelAll();
        store=new CalendarStore(target);
    }

    private PendingIntent fastAlarm() {
        Intent alarm=new Intent(target,FastSyncReceiver.class)
            .setAction(FastSyncReceiver.ACTION_REFRESH)
            .setData(Uri.parse("raspi-calendar://background-refresh"));
        return PendingIntent.getBroadcast(target,13015,alarm,
            PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE);
    }

    @Test public void backgroundAlarmStartsAutomaticallyAndRespectsPause() {
        store.saveConnection("https://raspi.jonnyontherun.org",
            "synthetic-private-test-token-with-no-network-use-12345678");
        store.setLiveEnabled(true);
        try {
            FastSyncReceiver.schedule(target);
            assertNotNull("A silent background refresh alarm must exist",fastAlarm());
            store.setLiveEnabled(false);
            FastSyncReceiver.schedule(target);
            assertNull("Pausing background updates cancels the refresh alarm",fastAlarm());
        } finally {
            FastSyncReceiver.cancel(target);
        }
    }

    @Test public void foregroundServiceIsNotRegisteredOrPermitted() throws Exception {
        PackageInfo pkg=target.getPackageManager().getPackageInfo(
            target.getPackageName(),PackageManager.GET_SERVICES|PackageManager.GET_PERMISSIONS);
        for(android.content.pm.ServiceInfo service:pkg.services)
            assertFalse("No ongoing foreground calendar watcher allowed",
                service.name.endsWith(".LiveSyncService"));
        assertFalse("No foreground-service permission for invisible watcher",
            Arrays.asList(pkg.requestedPermissions).contains(
                "android.permission.FOREGROUND_SERVICE"));
    }

    @Test public void lateDownloadedOngoingAppointmentGetsLocalAlarmAndNotification() throws Exception {
        if(Build.VERSION.SDK_INT>=33) {
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission(target.getPackageName(),
                    Manifest.permission.POST_NOTIFICATIONS);
        }
        long now=System.currentTimeMillis();
        JSONObject event=new JSONObject()
            .put("key","fast-poll-late-event")
            .put("title","Urgent recently added appointment")
            .put("startEpochMs",now-35_000L)
            .put("endEpochMs",now+10*60_000L)
            .put("reminderMinutes",10) // the reminder was due before creation
            .put("allDay",false)
            .put("chatgpt",false)
            .put("allDayAlertEpochMs",0);
        JSONObject snapshot=new JSONObject()
            .put("version",1)
            .put("lastSync","2026-10-12T12:00:00Z")
            .put("events",new JSONArray().put(event));
        store.replaceSnapshot(snapshot);
        CalendarEvent item=CalendarEvent.fromJson(event);
        int scheduled=ReminderScheduler.reschedule(target,Collections.emptyList(),
            store.events());
        assertEquals("Late but still-ongoing appointments must get a catch-up alarm",
            1,scheduled);
        NotificationManager manager=target.getSystemService(NotificationManager.class);
        int id=item.key.hashCode() & 0x7fffffff;
        try {
            long deadline=SystemClock.uptimeMillis()+12000;
            boolean posted=false;
            while(SystemClock.uptimeMillis()<deadline) {
                for(StatusBarNotification notification:manager.getActiveNotifications())
                    if(notification.getId()==id) posted=true;
                if(posted) break;
                SystemClock.sleep(100);
            }
            assertTrue("Android must post the locally scheduled catch-up reminder",posted);
            assertTrue("Notification must be deduplicated after first delivery",
                store.isDelivered(item));
        } finally {
            manager.cancel(id);
            ReminderScheduler.cancel(target,item);
        }
    }

    @Test public void realHttpsFeedAndUnchangedSnapshotWhenTokenProvided() throws Exception {
        String token=InstrumentationRegistry.getArguments().getString("calendarTestToken","");
        Assume.assumeTrue("Read-only external integration is opt-in",token.length()>32);
        store.saveConnection("https://raspi.jonnyontherun.org",token);
        String first=SyncEngine.run(target);
        assertTrue("Initial Raspi fetch failed: "+first,first.startsWith("Synced "));
        assertTrue(store.lastSuccessMs()>0);
        assertTrue(store.lastRevision().matches("[a-f0-9]{64}"));
        String second=SyncEngine.tryFastRun(target);
        assertTrue("Second HTTPS check failed: "+second,
            second.startsWith("Checked ") || second.startsWith("Synced "));
    }
}
