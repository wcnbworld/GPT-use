package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class OverlayRecoveryTest {
 @Test public void transientPermissionLossWaitsThenRestoresRequestedSession(){assertEquals(OverlayRecovery.State.ACTIVE,OverlayRecovery.state(true,true));assertEquals(OverlayRecovery.State.WAITING,OverlayRecovery.state(true,false));assertEquals(OverlayRecovery.State.ACTIVE,OverlayRecovery.state(true,true));}
 @Test public void explicitStopRemainsStoppedEvenAfterPermissionReturns(){assertEquals(OverlayRecovery.State.OFF,OverlayRecovery.state(false,false));assertEquals(OverlayRecovery.State.OFF,OverlayRecovery.state(false,true));assertFalse(OverlayRecovery.resume(false,false,true));}
 @Test public void attachedHiddenPaymentWindowIsNotRecreated(){assertFalse(OverlayRecovery.replaceDetached(true,true,1000,100000));assertFalse(OverlayRecovery.replaceDetached(false,false,1000,100000));assertFalse(OverlayRecovery.replaceDetached(true,false,1000,3999));assertTrue(OverlayRecovery.replaceDetached(true,false,1000,4000));}
 @Test public void pendingAttachAndRevokedPermissionDoNotTriggerReplacement(){assertFalse(OverlayRecovery.replaceDetached(true,false,0,5000));assertFalse(OverlayRecovery.resume(true,false,false));assertFalse(OverlayRecovery.resume(true,true,true));assertTrue(OverlayRecovery.resume(true,false,true));}
 @Test public void aFinishedGestureHideResumesWhenTheScreenAndPermissionReturn(){
  assertFalse(OverlayRecovery.showCharacter(true,false,1800,1799));
  assertFalse(OverlayRecovery.showCharacter(false,false,1800,1800));
  assertFalse(OverlayRecovery.showCharacter(true,true,1800,2000));
  assertTrue(OverlayRecovery.showCharacter(true,false,1800,2000));
 }
}
