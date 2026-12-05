package com.hans.android.calendarreminder;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

public final class SyncJobService extends JobService {
    private static final int PERIODIC_ID=13011;
    private static final int IMMEDIATE_ID=13012;
    private final java.util.concurrent.ConcurrentHashMap<Integer,java.util.concurrent.atomic.AtomicBoolean> activeJobs=new java.util.concurrent.ConcurrentHashMap<>();

    public static void ensurePeriodic(Context c) {
        if(!new CalendarStore(c).liveEnabled()) return;
        JobScheduler js=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if(js.getPendingJob(PERIODIC_ID)!=null) return;
        JobInfo job=new JobInfo.Builder(PERIODIC_ID,new ComponentName(c,SyncJobService.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(15*60_000L).setPersisted(true).build();
        js.schedule(job);
    }
    public static void stopPeriodic(Context c) {
        JobScheduler js=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        js.cancel(PERIODIC_ID);
    }
    public static void requestSync(Context c) {
        ensurePeriodic(c);
        JobScheduler js=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        JobInfo job=new JobInfo.Builder(IMMEDIATE_ID,new ComponentName(c,SyncJobService.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(0).setOverrideDeadline(20_000).build();
        js.schedule(job);
    }

    @Override public boolean onStartJob(JobParameters params) {
        CalendarStore store=new CalendarStore(this);
        if(!store.liveEnabled() && store.pendingEnrollment()==null) return false;
        java.util.concurrent.atomic.AtomicBoolean running=new java.util.concurrent.atomic.AtomicBoolean(true);
        activeJobs.put(params.getJobId(),running);
        new Thread(()->{
            try { SyncEngine.run(getApplicationContext()); }
            finally {
                activeJobs.remove(params.getJobId(),running);
                if(running.get()) jobFinished(params,false);
            }
        },"raspi-calendar-sync").start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        java.util.concurrent.atomic.AtomicBoolean running=activeJobs.remove(params.getJobId());
        if(running!=null) running.set(false);
        // The bounded network operation cannot finish another concurrent job.
        return true;
    }
}
