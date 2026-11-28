package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class InteractionPriorityTest {
    @Test public void typingCanRenewReleaseOrExpireWithoutPermanentlySilencingPet(){
        InteractionPriority p=new InteractionPriority();p.input("main",true,100);assertTrue(p.blocked(14999));
        p.input("main",true,10000);assertTrue(p.blocked(24999));assertFalse(p.blocked(25000));
        p.input("main",true,30000);p.input("floating",true,30000);p.input("main",false,30001);assertTrue(p.blocked(30002));p.input("floating",false,30003);assertFalse(p.blocked(30004));
    }
    @Test public void manualMessagesKeepAutoSpeechQuietAfterInputLosesFocus(){
        InteractionPriority p=new InteractionPriority();p.input("main",true,0);p.manual(10);p.input("main",false,11);assertTrue(p.blocked(8009));assertFalse(p.blocked(8010));
    }
}
