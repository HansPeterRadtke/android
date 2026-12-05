package com.hans.android.calendarreminder;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;

/**
 * No foreground service, no ongoing notification.
 *
 * A bounded background refresh complements JobScheduler. Android can throttle
 * even exact allow-while-idle alarms in Doze, so this is not a substitute for
 * OS push messaging if strict instant delivery is required while asleep.
 */
public final class FastSyncReceiver extends BroadcastReceiver {
    static final String ACTION_REFRESH="com.hans.android.calendarreminder.FAST_REFRESH";
    static final long INTERVAL_MILLIS=45_000L;

    private static PendingIntent pending(Context context,int flags) {
        Intent intent=new Intent(context,FastSyncReceiver.class)
            .setAction(ACTION_REFRESH)
            .setData(Uri.parse("raspi-calendar://background-refresh"));
        return PendingIntent.getBroadcast(context,13015,intent,
            flags|PendingIntent.FLAG_IMMUTABLE);
    }

    static void schedule(Context context) {
        CalendarStore store=new CalendarStore(context);
        if(store.pendingEnrollment()==null && (!store.configured() || !store.liveEnabled())) {
            cancel(context);
            return;
        }
        AlarmManager manager=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent intent=pending(context,PendingIntent.FLAG_UPDATE_CURRENT);
        long next=SystemClock.elapsedRealtime()+INTERVAL_MILLIS;
        if(ReminderScheduler.exactAvailable(context)) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,next,intent);
                return;
            } catch(SecurityException restricted) {
                store.setLiveStatus("Background refresh may be delayed by Android");
            }
        }
        // Permissionless fallback is less precise; never misrepresent it as exact.
        manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,next,intent);
    }

    static void cancel(Context context) {
        AlarmManager manager=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent existing=pending(context,PendingIntent.FLAG_NO_CREATE);
        if(existing!=null) {
            manager.cancel(existing);
            existing.cancel();
        }
    }

    @Override public void onReceive(Context context,Intent intent) {
        if(intent==null || !ACTION_REFRESH.equals(intent.getAction())) return;
        Context app=context.getApplicationContext();
        // Reschedule before any slow network work so a network error cannot
        // permanently disable future background checks.
        CalendarStore store=new CalendarStore(app);
        if(store.pendingEnrollment()==null && (!store.configured() || !store.liveEnabled())) {
            cancel(app);
            return;
        }
        schedule(app);
        PendingResult pending=goAsync();
        try {
            Thread worker=new Thread(()->{
                try {
                    String result=SyncEngine.tryFastRun(app);
                    if(result.startsWith("Synced ")) {
                        app.sendBroadcast(new Intent(VisibleCalendarWatcher.ACTION_SYNC_COMPLETE)
                            .setPackage(app.getPackageName()).putExtra("changed",true));
                    }
                } catch(RuntimeException error) {
                    new CalendarStore(app).markError("Background synchronization error");
                } finally {
                    pending.finish();
                }
            },"raspi-calendar-background-refresh");
            worker.setDaemon(true);
            worker.start();
        } catch(RuntimeException error) {
            pending.finish();
        }
    }
}
