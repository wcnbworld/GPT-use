package com.requiem.pet;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class AutoWatchPolicyTest {
    final Set<String> selected=new HashSet<>(Arrays.asList("com.example.shop","com.example.food"));
    ForegroundContext.Info app(String pkg){return new ForegroundContext.Info("ready","window",pkg,pkg);}
    final ForegroundContext.Info shop=app("com.example.shop"),food=app("com.example.food"),home=app("com.example.home");
    AutoWatchPolicy.Action step(AutoWatchPolicy p,ForegroundContext.Info app,boolean running,boolean owned,boolean ready,long now){return p.step(true,selected,app,running,owned,ready,false,now,15);}
    @Test public void enteringSelectedAppStartsOnlyWithAnAuthorisedReadySession(){
        AutoWatchPolicy p=new AutoWatchPolicy();assertEquals(AutoWatchPolicy.Action.NONE,step(p,shop,false,false,false,0));assertEquals(AutoWatchPolicy.Action.START,step(p,shop,false,false,true,1000));assertEquals(AutoWatchPolicy.Action.NONE,step(p,shop,true,true,true,2000));assertEquals(AutoWatchPolicy.Action.NONE,step(p,home,false,false,true,3000));
    }
    @Test public void leavingPausesImmediatelyAndStopsAfterDelayButReturnCancelsTimer(){
        AutoWatchPolicy p=new AutoWatchPolicy();step(p,shop,true,true,true,0);
        assertEquals(AutoWatchPolicy.Action.WAIT,step(p,home,true,true,true,1000));assertFalse(AutoWatchPolicy.frameAllowed(shop,home,selected));
        assertEquals(AutoWatchPolicy.Action.WAIT,step(p,home,true,true,true,15999));assertEquals(AutoWatchPolicy.Action.NONE,step(p,shop,true,true,true,16000));
        assertEquals(AutoWatchPolicy.Action.WAIT,step(p,home,true,true,true,20000));assertEquals(AutoWatchPolicy.Action.STOP,step(p,home,true,true,true,35000));
    }
    @Test public void switchingBetweenSelectedAppsDoesNotStopButCannotSendThePreviousAppsFrame(){
        AutoWatchPolicy p=new AutoWatchPolicy();step(p,shop,true,true,true,0);assertEquals(AutoWatchPolicy.Action.NONE,step(p,food,true,true,true,20000));assertFalse(AutoWatchPolicy.frameAllowed(shop,food,selected));assertTrue(AutoWatchPolicy.frameAllowed(food,food,selected));
    }
    @Test public void cachedOrUnknownIdentityCannotStartOrUpload(){
        ForegroundContext.Info cached=new ForegroundContext.Info("ready","cached",shop.packageName,"shop");AutoWatchPolicy p=new AutoWatchPolicy();assertEquals(AutoWatchPolicy.Action.NONE,step(p,cached,false,false,true,0));assertFalse(AutoWatchPolicy.frameAllowed(cached,shop,selected));assertFalse(AutoWatchPolicy.frameAllowed(home,shop,selected));assertFalse(AutoWatchPolicy.frameAllowed(shop,ForegroundContext.unknown("locked"),selected));
    }
    @Test public void manualStopPreventsImmediateRestartUntilTheAppChanges(){
        AutoWatchPolicy p=new AutoWatchPolicy();step(p,shop,true,true,true,0);p.manualStop(shop);assertEquals(AutoWatchPolicy.Action.NONE,step(p,shop,false,false,true,1000));step(p,home,false,false,true,2000);assertEquals(AutoWatchPolicy.Action.START,step(p,shop,false,false,true,3000));
        p.manualStop(shop);assertEquals(AutoWatchPolicy.Action.START,step(p,food,false,false,true,4000));
    }
    @Test public void manualSessionIsNotStoppedOrAdoptedByAutomaticRules(){
        AutoWatchPolicy p=new AutoWatchPolicy();assertEquals(AutoWatchPolicy.Action.NONE,step(p,home,true,false,true,1000));assertEquals(AutoWatchPolicy.Action.NONE,step(p,home,true,false,true,600000));assertEquals(AutoWatchPolicy.Action.NONE,p.step(false,selected,shop,true,false,true,false,700000,15));assertEquals(AutoWatchPolicy.Action.STOP,p.step(false,selected,shop,true,true,true,false,700000,15));
    }
    @Test public void cancelledPermissionIsNotRequestedRepeatedlyInSameApp(){
        AutoWatchPolicy p=new AutoWatchPolicy();assertTrue(p.mayRequestPermission(shop));p.permissionRequested(shop);assertFalse(p.mayRequestPermission(shop));p.observePermissionContext(app("com.requiem.pet"),"com.requiem.pet");assertFalse(p.mayRequestPermission(shop));p.observePermissionContext(home,"com.requiem.pet");assertTrue(p.mayRequestPermission(shop));
    }
    @Test public void floatingInputCannotKeepAnUnconfirmedSessionAliveForever(){
        AutoWatchPolicy p=new AutoWatchPolicy();ForegroundContext.Info cached=new ForegroundContext.Info("ready","cached",shop.packageName,"shop");step(p,home,true,true,true,1000);
        assertEquals(AutoWatchPolicy.Action.STOP,p.step(true,selected,cached,true,true,true,true,30000,15));assertFalse(AutoWatchPolicy.frameAllowed(cached,shop,selected));assertEquals(AutoWatchPolicy.Action.STOP,step(p,home,true,true,true,31000));assertEquals(AutoWatchPolicy.Action.STOP,step(p,home,true,true,true,46000));
    }
    @Test public void countdownExpiresWithoutBeingResetByUnknownOrCachedWindows(){
        AutoWatchPolicy p=new AutoWatchPolicy();step(p,shop,true,true,true,0);assertEquals(AutoWatchPolicy.Action.WAIT,step(p,home,true,true,true,1000));assertEquals(15,p.remainingSeconds(1000,15));assertEquals(1,p.remainingSeconds(15999,15));assertEquals(AutoWatchPolicy.Action.STOP,step(p,ForegroundContext.unknown("unavailable"),true,true,true,16000));assertEquals(0,p.remainingSeconds(16000,15));assertEquals(AutoWatchPolicy.Action.NONE,step(p,shop,true,true,true,17000));assertEquals(0,p.remainingSeconds(17000,15));
    }
    @Test public void invalidIntervalsAreRejected(){for(int v:new int[]{0,-1,601,Integer.MAX_VALUE})try{AutoWatchPolicy.seconds(v);fail();}catch(IllegalArgumentException expected){}for(int v:new int[]{1,15,600})assertEquals(v,AutoWatchPolicy.seconds(v));}
}
