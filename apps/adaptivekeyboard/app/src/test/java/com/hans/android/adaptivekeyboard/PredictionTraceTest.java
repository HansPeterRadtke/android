package com.hans.android.adaptivekeyboard;

import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public final class PredictionTraceTest {
    @After public void cleanup(){PredictionTrace.clear();}
    private void record(long ticket,int n,String text){
        GemmaPrompt.Request original=GemmaPrompt.request(text,"",Arrays.asList(
            new GemmaPrompt.Evidence("candidate",4,2,2,0,0,0)),Collections.emptyList());
        GemmaPrompt.Request actual=ContextPrediction.prepare(original,"en");
        PredictionTrace.record(ticket,n,"direct_context",original,actual,Arrays.asList("candidate"),
            Arrays.asList(new GemmaPrompt.ScoredWord("candidate",-2)),Arrays.asList("candidate"),
            Arrays.asList("","candidate","","","candidate",""),new long[11]);
    }
    @Test public void recordingRequiresExplicitStartAndAllowedField(){
        PredictionTrace.clear();
        record(PredictionTrace.ticket(true),1,"never recorded");
        PredictionTrace.begin();
        record(PredictionTrace.ticket(false),2,"outside editor");
        long old=PredictionTrace.ticket(true);
        PredictionTrace.begin();
        record(old,3,"stale worker");
        long current=PredictionTrace.ticket(true);
        record(current,4,"test text");
        PredictionTrace.tap(current,4,4,"candidate");
        String report=PredictionTrace.stopAndReport();
        assertTrue(report.contains("Captured records: 1"));
        assertTrue(report.contains("Actual model input: \"test text\""));
        assertTrue(report.contains("Previous-policy input:"));
        assertTrue(report.contains("Tapped position 4: \"candidate\""));
        assertFalse(report.contains("never recorded"));
        assertFalse(report.contains("outside editor"));
        assertFalse(report.contains("stale worker"));
        record(current,5,"after stop");
        assertFalse(PredictionTrace.stopAndReport().contains("after stop"));
    }
    @Test public void boundedAndExplicitlyClearable(){
        PredictionTrace.begin();long ticket=PredictionTrace.ticket(true);
        for(int i=0;i<30;i++)record(ticket,i,"sample-"+i+"-end");
        String r=PredictionTrace.stopAndReport();
        assertTrue(r.contains("Captured records: 24"));
        assertFalse(r.contains("sample-0-end"));
        assertTrue(r.contains("sample-29-end"));
        PredictionTrace.clear();
        assertTrue(PredictionTrace.stopAndReport().contains("Captured records: 0"));
    }
}
