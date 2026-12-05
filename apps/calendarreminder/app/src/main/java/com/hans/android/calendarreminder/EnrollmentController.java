package com.hans.android.calendarreminder;

import android.content.Context;
import java.util.List;

/** Serializes enrollment initiation and completion across UI and background jobs. */
final class EnrollmentController {
    private EnrollmentController() {}
    static synchronized void request(Context c,String server,int minutes) throws Exception {
        CalendarStore store=new CalendarStore(c);
        EnrollmentClient.Session pending=store.pendingEnrollment();
        if(pending!=null) {
            if(!pending.server.equals(server)) throw new IllegalStateException("Cancel the previous request first.");
            return;
        }
        store.savePendingEnrollment(EnrollmentClient.begin(server,minutes));
    }
    static synchronized void cancel(Context c) {new CalendarStore(c).clearPendingEnrollment();}
    static synchronized String advance(Context c,int connect,int read) {
        CalendarStore store=new CalendarStore(c);
        EnrollmentClient.Session session=store.pendingEnrollment();
        if(session==null) return "Connect to Raspi in Settings.";
        try {
            String token=EnrollmentClient.poll(session,connect,read);
            if(token==null) return "Waiting for owner approval in the Raspi portal.";
            List<CalendarEvent> previous=store.events();
            store.saveConnection(session.server,token);
            store.setLeadMinutes(session.minutes);
            store.clearPendingEnrollment();
            ReminderScheduler.reschedule(c,previous,store.events());
            return "Device approved.";
        }catch(EnrollmentClient.Expired ex) {
            store.clearPendingEnrollment();
            return "Approval request expired. Request a new connection.";
        }catch(Exception ex) {
            return "Approval check unavailable; will retry.";
        }
    }
}
