package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.requiem.pet.DepartureDeliveryPolicy.State.*;
public class DepartureDeliveryPolicyTest {
 private DepartureDeliveryPolicy.State state(long now,long fix,double distance,double accuracy,boolean unlocked,boolean overlay,boolean quiet,boolean game,boolean busy,boolean voice){return DepartureDeliveryPolicy.evaluate(true,1000,fix,now,distance,accuracy,300,unlocked,overlay,quiet,game,busy,voice);}
 @Test public void confirmedFreshOutsideCanDisplay(){assertEquals(READY,state(61000,61000,500,20,true,true,false,false,false,false));}
 @Test public void lockAndEveryQuietBusyConditionHaveDistinctWaitingReasons(){assertEquals(WAIT_UNLOCK,state(61000,61000,500,20,false,true,false,false,false,false));assertEquals(WAIT_OVERLAY,state(61000,61000,500,20,true,false,false,false,false,false));assertEquals(WAIT_QUIET,state(61000,61000,500,20,true,true,true,false,false,false));assertEquals(WAIT_GAME,state(61000,61000,500,20,true,true,false,true,false,false));assertEquals(WAIT_BUSY,state(61000,61000,500,20,true,true,false,false,true,false));assertEquals(WAIT_VOICE,state(61000,61000,500,20,true,true,false,false,false,true));}
 @Test public void savingSettingsCannotMakeAnOldPositionSafeToDisplay(){assertEquals(WAIT_LOCATION,state(200000,1000,500,20,true,true,false,false,false,false));assertEquals(WAIT_LOCATION,state(61000,-1,500,20,true,true,false,false,false,false));}
 @Test public void returningToTheUncertaintyBandBlocksTheAlreadyPendingReminder(){assertEquals(WAIT_OUTSIDE,state(61000,61000,320,30,true,true,false,false,false,false));assertEquals(WAIT_OUTSIDE,state(61000,61000,10,20,true,true,false,false,false,false));assertEquals(READY,state(62000,62000,351,50,true,true,false,false,false,false));}
 @Test public void tenMinuteExpiryAndClockResetNeverDeliverLateReminders(){assertEquals(READY,state(601000,601000,500,20,true,true,false,false,false,false));assertEquals(EXPIRED,state(601001,601001,500,20,true,true,false,false,false,false));assertEquals(EXPIRED,state(999,999,500,20,true,true,false,false,false,false));assertEquals(NONE,DepartureDeliveryPolicy.evaluate(false,0,-1,0,-1,-1,300,true,true,false,false,false,false));}
}
