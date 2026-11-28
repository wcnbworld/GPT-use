package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class QuickCaptureExpiryTest {
    @Test public void endsOnceThreeSecondsAfterCapture(){QuickCaptureExpiry expiry=new QuickCaptureExpiry();assertFalse(expiry.stop(1,100,false));expiry.arm(1,100);assertFalse(expiry.stop(1,3099,false));assertTrue(expiry.stop(1,3100,false));assertFalse(expiry.stop(1,3200,false));}
    @Test public void reopeningTogetherKeepsSessionAndDisarmsOldTimer(){QuickCaptureExpiry expiry=new QuickCaptureExpiry();expiry.arm(1,100);assertFalse(expiry.stop(1,3100,true));assertFalse(expiry.armed());assertFalse(expiry.stop(1,5000,false));}
    @Test public void oldTimerCannotStopNewProjectionService(){QuickCaptureExpiry expiry=new QuickCaptureExpiry();expiry.arm(1,100);assertFalse(expiry.stop(2,3100,false));assertFalse(expiry.armed());}
    @Test public void newManualCaptureMayCancelPendingExpiry(){QuickCaptureExpiry expiry=new QuickCaptureExpiry();expiry.arm(1,100);expiry.cancel();assertFalse(expiry.stop(1,3100,false));}
    @Test public void newerQuickCaptureResetsTheDelay(){QuickCaptureExpiry expiry=new QuickCaptureExpiry();expiry.arm(1,100);expiry.arm(1,2000);assertFalse(expiry.stop(1,3100,false));assertTrue(expiry.stop(1,5000,false));}
}
