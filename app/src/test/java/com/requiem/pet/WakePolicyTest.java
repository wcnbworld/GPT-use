package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class WakePolicyTest {
    @Test public void oneWakeStartsOneVoiceSessionAndHonorsCooldown(){
        WakePolicy p=new WakePolicy();int token=p.update(true,0);assertTrue(token>=0);assertTrue(p.hit(token,10));assertFalse(p.hit(token,11));assertEquals(-1,p.update(true,5010));assertEquals(-1,p.update(true,8009));int next=p.update(true,8010);assertTrue(next>=0);assertTrue(p.hit(next,8011));
    }
    @Test public void lockingOrVoiceHandoffInvalidatesAlreadyDecodedAudio(){
        WakePolicy p=new WakePolicy();int before=p.update(true,0);assertEquals(-1,p.update(false,1));assertFalse(p.hit(before,2));int after=p.update(true,3);assertFalse(p.hit(before,4));assertTrue(p.hit(after,5));
    }
    @Test public void voiceSessionCanStayPausedLongerThanLaunchCooldown(){
        WakePolicy p=new WakePolicy();int t=p.update(true,0);assertTrue(p.hit(t,1));assertEquals(-1,p.update(false,30000));assertFalse(p.hit(t,30001));int fresh=p.update(true,30002);assertTrue(p.hit(fresh,30003));
    }
    @Test public void changingWordOrStoppingRejectsPreviousGeneration(){
        WakePolicy p=new WakePolicy();int old=p.update(true,0);p.stop();assertFalse(p.hit(old,10));int fresh=p.update(true,20);assertFalse(p.hit(old,21));assertTrue(p.hit(fresh,22));
    }
    @Test public void pausedUpdatesNeverAuthorizeAKeyword(){WakePolicy p=new WakePolicy();for(int i=0;i<100;i++){assertEquals(-1,p.update(false,i*1000));assertFalse(p.hit(0,i*1000));}}
}
