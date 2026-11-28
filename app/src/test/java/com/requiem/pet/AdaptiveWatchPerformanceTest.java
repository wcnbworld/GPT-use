package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class AdaptiveWatchPerformanceTest {
    @Test public void fallbackSlowsWhileIdleOrScreenOffButHonorsShortLeaveDelays(){
        assertEquals(5000,AutoCheckCadence.interval(true,false,15));assertEquals(2000,AutoCheckCadence.interval(true,true,15));
        assertEquals(1000,AutoCheckCadence.interval(true,true,1));assertEquals(30000,AutoCheckCadence.interval(false,true,1));
    }
    @Test public void checkoutPriorityRetainsFastSamplingAndManualCaptureCanBypassTimers(){
        CaptureCadence cadence=new CaptureCadence();cadence.together(true);assertEquals(1000,cadence.intervalMs());
        for(int i=0;i<4;i++)cadence.processed(i*2000,false);assertEquals(2000,cadence.intervalMs());
        cadence.purchase(true);assertTrue(cadence.due(6001));assertEquals(750,cadence.intervalMs());
        for(int i=0;i<4;i++)cadence.processed(7000+i*1000,false);assertEquals(1000,cadence.intervalMs());
        cadence.purchase(false);assertTrue(cadence.due(10001));assertEquals(1000,cadence.intervalMs());
        cadence.together(false);assertEquals(8000,cadence.intervalMs());
    }
}
