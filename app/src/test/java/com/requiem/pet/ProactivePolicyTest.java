package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProactivePolicyTest {
    private final long start = 1_700_000_000_000L;
    @Test public void noImmediateRequestAndRetriesRespectTheInterval() {
        ProactivePolicy policy = new ProactivePolicy();
        assertFalse(policy.eligible(start, 12, 600, true, true, false, true, false, false, false));
        assertFalse(policy.eligible(start + 9 * 60000, 12, 600, true, true, false, true, false, false, false));
        assertTrue(policy.eligible(start + 10 * 60000, 12, 600, true, true, false, true, false, false, false));
        policy.attempted(start + 10 * 60000);
        assertFalse(policy.eligible(start + 11 * 60000, 12, 600, true, true, false, true, false, false, false));
    }
    @Test public void nightLockFocusQuietSleepMissingKeyAndBusySuppressRequests() {
        ProactivePolicy policy = new ProactivePolicy(); policy.attempted(start);
        long now = start + 30 * 60000;
        assertFalse(policy.eligible(now, 23, 600, true, true, false, true, false, false, false));
        assertFalse(policy.eligible(now, 7, 600, true, true, false, true, false, false, false));
        assertFalse(policy.eligible(now, 12, 600, true, true, false, false, false, false, false));
        assertFalse(policy.eligible(now, 12, 600, true, true, false, true, true, false, false));
        assertFalse(policy.eligible(now, 12, 600, true, true, false, true, false, true, false));
        assertFalse(policy.eligible(now, 12, 600, true, true, false, true, false, false, true));
        assertFalse(policy.eligible(now, 12, 600, true, false, false, true, false, false, false));
        assertFalse(policy.eligible(now, 12, 600, true, true, true, true, false, false, false));
        assertFalse(policy.eligible(now, 12, 600, false, true, false, true, false, false, false));
        assertTrue(policy.eligible(now, 12, 600, true, true, false, true, false, false, false));
    }
    @Test public void DesktopGreetingIntervalRunsWhileUserInteractsAndLegacyPolicyStillWorks(){
        ProactivePolicy policy=new ProactivePolicy();policy.timed(true,start);policy.userActive(start+290000);
        assertFalse(policy.eligible(start+299000,12,300,true,true,false,true,false,false,false));
        assertTrue(policy.eligible(start+300000,12,300,true,true,false,true,false,false,false));
        policy.attempted(start+300000);policy.userActive(start+590000);
        assertTrue(policy.eligible(start+600000,12,300,true,true,false,true,false,false,false));
        policy.timed(false,start+600000);policy.userActive(start+890000);
        assertFalse(policy.eligible(start+900000,12,300,true,true,false,true,false,false,false));
    }
    @Test public void interactionAndClockRollbackResetCooldown() {
        ProactivePolicy policy = new ProactivePolicy(); policy.attempted(start);
        policy.userActive(start + 9 * 60000);
        assertFalse(policy.eligible(start + 10 * 60000, 12, 600, true, true, false, true, false, false, false));
        assertFalse(policy.eligible(start - 1000, 12, 600, true, true, false, true, false, false, false));
    }
}
