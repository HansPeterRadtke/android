package com.hans.android.adaptivekeyboard;

import org.junit.Test;
import static org.junit.Assert.*;

public class PredictionTimingsTest {
    @Test public void breakdownAccountsForEntireDisplayedLatency(){
        long m=1_000_000;
        long[] nativeMetrics={10*m,2*m,50*m,8*m,71*m,10,5,3,20,2,4};
        PredictionTimings.Sample s=new PredictionTimings.Sample(0,60*m,5*m,80*m,90*m,
            100*m,180*m,185*m,nativeMetrics);
        long sum=0;for(long stage:s.stages)sum+=stage;
        assertEquals(185*m,s.totalNs);assertEquals(s.totalNs,sum);
        assertEquals(3,s.batches);assertEquals(2,s.cacheHits);
    }
    @Test public void retainsOnlyTwentyNumericMeasurements(){
        PredictionTimings.clear();
        long[] nativeMetrics=new long[11];
        for(int i=0;i<25;i++)PredictionTimings.record(new PredictionTimings.Sample(0,0,0,0,0,0,0,i*1_000_000L,nativeMetrics));
        assertTrue(PredictionTimings.summary().contains("20 Messungen"));
        assertTrue(PredictionTimings.summary().contains("Median 15 ms"));
        PredictionTimings.clear();
        assertTrue(PredictionTimings.summary().contains("Noch keine"));
    }
}
