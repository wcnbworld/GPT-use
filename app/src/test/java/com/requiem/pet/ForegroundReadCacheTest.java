package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class ForegroundReadCacheTest {
    @Test public void delayedWatchReplyRequiresANewReadAndStillRejectsAnAppSwitch(){
        ForegroundReadCache cache=new ForegroundReadCache();java.util.Set<String> targets=java.util.Collections.singleton(shop.packageName);
        cache.publish(cache.epoch(),shop,0);assertNull(cache.current(3000));
        assertFalse(AutoWatchPolicy.frameAllowed(shop,cache.current(3000),targets));
        assertTrue(cache.publish(cache.epoch(),shop,3010));assertTrue(AutoWatchPolicy.frameAllowed(shop,cache.current(3060),targets));
        long ticket=cache.epoch();cache.invalidate();assertFalse(cache.publish(ticket,shop,3100));
        ForegroundContext.Info other=new ForegroundContext.Info("ready","root","com.example.other","other");
        cache.publish(cache.epoch(),other,3200);assertFalse(AutoWatchPolicy.frameAllowed(shop,cache.current(3250),targets));
        assertFalse(ForegroundContext.stillMatches(shop,cache.current(3250)));
    }
    @Test public void unchangedReadsKeepIdentityStableButEventsAndDifferentAppsInvalidateFastFrames(){
        ForegroundReadCache cache=new ForegroundReadCache();cache.publish(cache.epoch(),shop,1000);long stamp=cache.identityVersion();
        cache.publish(cache.epoch(),shop,1500);assertEquals(stamp,cache.identityVersion());assertEquals(stamp,cache.identityVersionIfMatches(shop));
        cache.invalidate();assertNotEquals(stamp,cache.identityVersion());assertEquals(-1,cache.identityVersionIfMatches(shop));
        cache.publish(cache.epoch(),shop,1600);long next=cache.identityVersion();
        ForegroundContext.Info other=new ForegroundContext.Info("ready","root","com.example.other","other");cache.publish(cache.epoch(),other,1700);
        assertNotEquals(next,cache.identityVersion());assertEquals(-1,cache.identityVersionIfMatches(shop));
    }
    final ForegroundContext.Info shop=new ForegroundContext.Info("ready","window","com.example.shop","shop");
    @Test public void passiveBurstsWaitForTheMinimumGapWithoutDelayingExplicitFreshReads(){
        assertEquals(0,ForegroundReadCache.passiveDelay(0,-1));
        assertEquals(500,ForegroundReadCache.passiveDelay(1000,1000));
        assertEquals(1,ForegroundReadCache.passiveDelay(1499,1000));
        assertEquals(0,ForegroundReadCache.passiveDelay(1500,1000));
        assertEquals(0,ForegroundReadCache.passiveDelay(900,1000));
    }
    @Test public void observationsExpireInsteadOfRetainingAnOldForeground(){
        ForegroundReadCache cache=new ForegroundReadCache();assertNull(cache.current(0));
        assertTrue(cache.publish(cache.epoch(),shop,1000));assertSame(shop,cache.current(1750));
        assertNull(cache.current(1751));assertNull(cache.current(999));
    }
    @Test public void appChangesInvalidateBothTheObservationAndReadsAlreadyInFlight(){
        ForegroundReadCache cache=new ForegroundReadCache();long old=cache.epoch();
        cache.publish(old,shop,1000);cache.invalidate();assertNull(cache.current(1001));
        assertFalse(cache.publish(old,shop,1002));assertNull(cache.current(1002));
        ForegroundContext.Info unknown=ForegroundContext.unknown("unavailable");
        assertTrue(cache.publish(cache.epoch(),unknown,1003));assertSame(unknown,cache.current(1003));
        assertFalse(cache.current(1003).verified());
    }
}
