package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;

public class ForegroundEventGateTest {
    @Test public void repeatedStateAnnouncementsDoNotCreateAReadForEveryEvent(){
        ForegroundEventGate gate=new ForegroundEventGate();int accepted=0;
        for(int i=0;i<50;i++)if(gate.acceptState("com.example.shop",7,i*100))accepted++;
        assertEquals(4,accepted);
    }
    @Test public void appOrWindowChangesRemainImmediateDuringTheQuietPeriod(){
        ForegroundEventGate gate=new ForegroundEventGate();
        assertTrue(gate.acceptState("com.example.shop",1,100));
        assertFalse(gate.acceptState("com.example.shop",1,101));
        assertTrue(gate.acceptState("com.example.game",1,102));
        assertTrue(gate.acceptState("com.example.game",2,103));
        assertTrue(gate.acceptState("com.example.shop",1,104));
    }
    @Test public void realWindowIdentityEventsResetDeduplication(){
        ForegroundEventGate gate=new ForegroundEventGate();
        assertTrue(gate.acceptState("com.example.shop",1,100));
        assertFalse(gate.acceptState("com.example.shop",1,200));gate.windowsChanged();
        assertTrue(gate.acceptState("com.example.shop",1,201));
    }
    @Test public void unknownIdentityAndClockRollbackCannotBeSilenced(){
        ForegroundEventGate gate=new ForegroundEventGate();
        assertTrue(gate.acceptState(null,1,100));assertTrue(gate.acceptState(null,1,101));
        assertTrue(gate.acceptState("com.example.shop",-1,102));assertTrue(gate.acceptState("com.example.shop",-1,103));
        assertTrue(gate.acceptState("com.example.shop",1,200));assertTrue(gate.acceptState("com.example.shop",1,100));
        assertFalse(gate.acceptState("com.example.shop",1,1599));assertTrue(gate.acceptState("com.example.shop",1,1600));
    }
}
