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
    @Test public void copiedReportContainsEveryRetainedSampleAndEveryStage(){
        PredictionTimings.clear();
        try{
            long[] m=new long[11];
            m[5]=85;m[6]=75;m[7]=3;m[8]=15;m[9]=2;m[10]=4;
            for(int i=1;i<=25;i++)PredictionTimings.record(new PredictionTimings.Sample(
                0,0,0,0,0,0,0,i*1_000_000L,m));
            String report=PredictionTimings.debugReport();
            String[] lines=report.split("\\n");
            int header=-1;
            for(int i=0;i<lines.length;i++)if(lines[i].startsWith("sample,total,"))header=i;
            assertTrue(header>=0);
            assertEquals(20,lines.length-header-1);
            assertEquals("1,6,0,0,0,0,0,0,0,0,0,6,3,15,2,4,85,75",lines[header+1]);
            assertEquals("20,25,0,0,0,0,0,0,0,0,0,25,3,15,2,4,85,75",lines[lines.length-1]);
            assertTrue(report.contains("Median 16 ms"));
        }finally{PredictionTimings.clear();}
    }
    @Test public void editorReadCountersAreBoundedAndSeparateFromNeuralMeasurements(){
        PredictionTimings.clear();
        try{
            for(int i=1;i<=100;i++)PredictionTimings.recordEditRead(i*1_000_000L,i%2==0?1:4);
            PredictionTimings.recordEditCacheHit();
            assertTrue(PredictionTimings.editorReport().contains("100 attempts, 250 completed editor queries, 1 cached snapshots"));
            assertTrue(PredictionTimings.debugReport().contains("last 80 read timings: median 61 ms, max 100 ms"));
            assertTrue(PredictionTimings.summary().contains("Noch keine"));
        }finally{PredictionTimings.clear();}
        assertTrue(PredictionTimings.editorReport().contains("0 attempts, 0 completed editor queries, 0 cached snapshots"));
    }
    @Test public void emptyReportDoesNotInventMeasurements(){
        PredictionTimings.clear();
        String report=PredictionTimings.debugReport();
        assertTrue(report.contains("Noch keine"));
        assertTrue(report.endsWith("prompt_tokens,reused_context_tokens\n"));
    }
}
