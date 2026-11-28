package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class OutsidePolicyTest {
    @Test public void firstFrameDoesNotWaitEightSeconds(){assertTrue(OutsidePolicy.due(true,false,false,false,100,-1));}
    @Test public void hiddenPausedAndBusySessionsDoNotSample(){
        assertFalse(OutsidePolicy.due(false,false,false,false,10000,-1));
        assertFalse(OutsidePolicy.due(true,true,false,false,10000,-1));
        assertFalse(OutsidePolicy.due(true,false,true,false,10000,-1));
        assertFalse(OutsidePolicy.due(true,false,false,true,10000,-1));
    }
    @Test public void noBurstOrOverlapAfterSlowResponse(){
        assertFalse(OutsidePolicy.due(true,false,false,false,7999,0));
        assertTrue(OutsidePolicy.due(true,false,false,false,8000,0));
        assertFalse(OutsidePolicy.due(true,false,true,false,25000,0));
        assertTrue(OutsidePolicy.due(true,false,false,false,25000,0));
        assertFalse(OutsidePolicy.due(true,false,false,false,25001,25000));
    }
    @Test public void configurableIntervalRespectsBoundariesAndBusyRequests(){
        assertFalse(OutsidePolicy.due(true,false,false,false,999,0,1));assertTrue(OutsidePolicy.due(true,false,false,false,1000,0,1));
        assertFalse(OutsidePolicy.due(true,false,false,false,299999,0,300));assertTrue(OutsidePolicy.due(true,false,false,false,300000,0,300));
        assertFalse(OutsidePolicy.due(true,false,true,false,600000,0,1));assertTrue(OutsidePolicy.due(true,false,false,false,10,-1,300));
        assertTrue(OutsidePolicy.due(true,false,false,false,5000,0,3));assertFalse(OutsidePolicy.due(true,false,false,false,5000,0,8));
        for(int value:new int[]{0,-1,301,Integer.MAX_VALUE})try{OutsidePolicy.requireSeconds(value);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void manualReplyReceivesAFullIntervalEvenWhenModelIsSlow(){
        long baseline=OutsidePolicy.afterReply(1000,21000,true);
        assertFalse(OutsidePolicy.due(true,false,false,false,28999,baseline,8));
        assertTrue(OutsidePolicy.due(true,false,false,false,29000,baseline,8));
        assertTrue(OutsidePolicy.due(true,false,false,false,21001,-1,8)); // manual capture bypasses cooldown
    }
    @Test public void repeatedManualQuestionsRestartTheReplyReadingInterval(){
        long baseline=OutsidePolicy.afterReply(1000,2000,true);
        baseline=OutsidePolicy.afterReply(5000,30000,true);
        assertFalse(OutsidePolicy.due(true,false,false,false,37999,baseline,8));
        assertTrue(OutsidePolicy.due(true,false,false,false,38000,baseline,8));
        assertFalse(OutsidePolicy.due(true,false,true,false,100000,baseline,8));
    }
    @Test public void automaticReplyRetainsItsExistingCaptureCadence(){
        long baseline=OutsidePolicy.afterReply(1000,21000,false);
        assertEquals(1000,baseline);assertTrue(OutsidePolicy.due(true,false,false,false,21000,baseline,8));
    }
    @Test public void selectsOnlyConfiguredVisionProfile(){assertTrue(OutsidePolicy.watchProfile(true,true));assertFalse(OutsidePolicy.watchProfile(true,false));assertFalse(OutsidePolicy.watchProfile(false,true));}
    @Test public void rearAndFrontRotateWithDisplay(){
        assertEquals(90,OutsidePolicy.jpegRotation(90,0,false));assertEquals(0,OutsidePolicy.jpegRotation(90,90,false));assertEquals(270,OutsidePolicy.jpegRotation(90,180,false));
        assertEquals(0,OutsidePolicy.jpegRotation(270,90,true));assertEquals(180,OutsidePolicy.jpegRotation(270,270,true));
    }
}
