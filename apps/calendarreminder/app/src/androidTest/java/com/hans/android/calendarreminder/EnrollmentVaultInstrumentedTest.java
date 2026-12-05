package com.hans.android.calendarreminder;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class EnrollmentVaultInstrumentedTest {
    @Test public void enrollmentProofRoundTripAndPurposeIsolation() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String sample="synthetic-pairing-test-data";
        String protectedValue=CalendarVault.seal(context,"pending-enrollment",sample);
        assertNotEquals(sample,protectedValue);
        assertEquals(sample,CalendarVault.open(context,"pending-enrollment",protectedValue));
        assertEquals("",CalendarVault.open(context,"device-credential",protectedValue));
        assertNotEquals(protectedValue,CalendarVault.seal(context,"pending-enrollment",sample));
    }

    @Test public void approvalUrlContainsOnlyPublicId() throws Exception {
        String id="a123456789abcdef0123456789abcdef";
        String proof="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        EnrollmentClient.Session session=new EnrollmentClient.Session(
            "https://example.test",id,proof,System.currentTimeMillis()+60000,10);
        assertEquals("https://example.test/explorer/calendar/pair/approve?id="+id,session.approvalUrl());
        assertFalse(session.approvalUrl().contains(proof));
        EnrollmentClient.Session parsed=EnrollmentClient.Session.parse(session.serialize());
        assertEquals(session.id,parsed.id);
        assertEquals(session.proof,parsed.proof);
        assertEquals(session.minutes,parsed.minutes);
    }
}
