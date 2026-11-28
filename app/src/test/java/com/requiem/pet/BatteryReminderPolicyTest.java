package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class BatteryReminderPolicyTest {
    @Test public void changingThresholdRearmsForFutureCrossingsWithoutReplayingExistingLowState(){
        BatteryReminderPolicy p=fresh(30,false);observe(p,20,false,1000);take(p,4000,true);
        p.thresholdChanged(14,false,10);p.observe(10,false,false,10,5000,true,true,true);
        assertEquals(BatteryReminderPolicy.Event.LOW,p.take(8000,true,10,true,true,true));
        p.thresholdChanged(10,false,15);p.observe(10,false,false,15,9000,true,true,true);
        assertEquals(BatteryReminderPolicy.Event.NONE,p.take(12000,true,15,true,true,true));
    }
    private BatteryReminderPolicy fresh(int percent,boolean plugged){BatteryReminderPolicy p=new BatteryReminderPolicy("{}");observe(p,percent,plugged,0);return p;}
    private void observe(BatteryReminderPolicy p,int percent,boolean plugged,long now){p.observe(percent,plugged,percent==100,20,now,true,true,true);}
    private BatteryReminderPolicy.Event take(BatteryReminderPolicy p,long now,boolean allowed){return p.take(now,allowed,20,true,true,true);}
    @Test public void startupDoesNotReplayCurrentBatteryState(){for(int n:new int[]{15,50,100}){BatteryReminderPolicy p=fresh(n,n==100);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,5000,true));}}
    @Test public void pluggingIsDebouncedAndUnpluggingCancelsIt(){BatteryReminderPolicy p=fresh(50,false);observe(p,50,true,1000);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,3999,true));assertEquals(BatteryReminderPolicy.Event.PLUGGED,take(p,4000,true));assertTrue(p.text(BatteryReminderPolicy.Event.PLUGGED).contains("50%"));assertEquals(BatteryReminderPolicy.Event.NONE,take(p,5000,true));observe(p,50,false,6000);observe(p,50,true,7000);observe(p,50,false,7100);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,12000,true));}
    @Test public void fullIsOncePerChargeCycleEvenWithPercentBounceAndProcessRestart(){BatteryReminderPolicy p=fresh(90,true);observe(p,100,true,1000);assertEquals(BatteryReminderPolicy.Event.FULL,take(p,4000,true));observe(p,99,true,5000);observe(p,100,true,6000);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,10000,true));BatteryReminderPolicy restored=new BatteryReminderPolicy(p.encode());observe(restored,99,true,11000);observe(restored,100,true,12000);assertEquals(BatteryReminderPolicy.Event.NONE,take(restored,16000,true));observe(restored,95,false,17000);observe(restored,95,true,18000);observe(restored,100,true,19000);assertEquals(BatteryReminderPolicy.Event.FULL,take(restored,22000,true));}
    @Test public void lowBatteryNeedsHysteresisBeforeRepeating(){BatteryReminderPolicy p=fresh(30,false);observe(p,20,false,1000);assertEquals(BatteryReminderPolicy.Event.LOW,take(p,4000,true));observe(p,21,false,5000);observe(p,20,false,6000);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,10000,true));observe(p,25,false,11000);observe(p,20,false,12000);assertEquals(BatteryReminderPolicy.Event.LOW,take(p,15000,true));}
    @Test public void gameOrLockDefersOnlyCurrentAndRecentConditions(){BatteryReminderPolicy p=fresh(40,false);observe(p,40,true,1000);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,5000,false));assertEquals(BatteryReminderPolicy.Event.PLUGGED,take(p,6000,true));observe(p,100,true,7000);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,11000,false));observe(p,99,false,12000);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,15000,true));observe(p,20,false,16000);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,616001,true));}
    @Test public void fullTakesPriorityAndDisabledCategoriesDoNotFire(){BatteryReminderPolicy p=fresh(50,false);observe(p,100,true,1000);assertEquals(BatteryReminderPolicy.Event.FULL,take(p,4000,true));p=fresh(50,false);p.observe(100,true,true,20,1000,false,false,false);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,5000,true));}
    @Test public void invalidSamplesAndClearedPendingDoNotInventReminders(){BatteryReminderPolicy p=fresh(50,false);p.observe(-1,true,true,20,1000,true,true,true);assertEquals(BatteryReminderPolicy.Event.NONE,take(p,5000,true));observe(p,50,true,6000);p.clearPending();assertEquals(BatteryReminderPolicy.Event.NONE,take(p,10000,true));}
}
