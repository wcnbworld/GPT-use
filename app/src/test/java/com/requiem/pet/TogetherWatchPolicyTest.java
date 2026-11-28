package com.requiem.pet;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class TogetherWatchPolicyTest {
    @Test public void expiredIdentityBetweenOneSecondPulsesDoesNotRestartSettlement(){
        TogetherWatchPolicy gate=new TogetherWatchPolicy();ForegroundReadCache cache=new ForegroundReadCache();
        ForegroundContext.Info shop=new ForegroundContext.Info("ready","root","com.example.shop","shop");
        ScreenChangePolicy.Signature screen=frame(0xeeeeee);
        cache.publish(cache.epoch(),shop,0);
        assertFalse(gate.eligible(0,screen,true,false,shop.key()));
        assertNull(cache.current(1000));
        assertFalse(gate.eligible(1000,screen,false,false,shop.key(),true));
        cache.publish(cache.epoch(),shop,1010);
        assertTrue(gate.eligible(1060,screen,cache.current(1060).verified(),false,shop.key()));
        gate.attempted(1060,2);gate.completed(5000,screen,true);
        ScreenChangePolicy.Signature next=frame(0x4488aa);
        assertFalse(gate.eligible(6000,next,true,false,shop.key()));
        assertFalse(gate.eligible(7000,next,false,false,shop.key(),true));
        assertTrue(gate.eligible(7060,next,true,false,shop.key()));
    }
    @Test public void waitingForFreshIdentityNeverAuthorizesRequestsOrSkipsRealAppSettlement(){
        TogetherWatchPolicy gate=new TogetherWatchPolicy();ScreenChangePolicy.Signature screen=frame(0xeeeeee);
        assertFalse(gate.eligible(0,screen,true,false,"shop"));
        for(long at:new long[]{1000,2000,5000})assertFalse(gate.eligible(at,screen,false,false,"",true));
        assertTrue(gate.waitReason(5000).contains("前台应用"));
        assertFalse(gate.eligible(5100,screen,true,false,"other"));
        assertFalse(gate.eligible(5699,screen,true,false,"other"));
        assertTrue(gate.eligible(5700,screen,true,false,"other"));
        assertFalse(gate.eligible(5800,screen,false,false,"other"));
        assertFalse(gate.eligible(5900,screen,true,false,"other"));
        assertFalse(gate.eligible(6499,screen,true,false,"other"));
        assertTrue(gate.eligible(6500,screen,true,false,"other"));
    }
    @Test public void waitingReasonsDistinguishBusyCooldownAndAlreadyAnalysedFrames(){
        TogetherWatchPolicy gate=new TogetherWatchPolicy();ScreenChangePolicy.Signature screen=frame(0xeeeeee);
        assertFalse(gate.eligible(0,screen,true,false));assertTrue(gate.waitReason(0).contains("停稳"));
        assertFalse(gate.eligible(600,screen,true,true));assertTrue(gate.waitReason(600).contains("请求完成"));
        assertTrue(gate.eligible(700,screen,true,false));gate.attempted(700,2);gate.completed(1000,screen,false);
        assertFalse(gate.eligible(2000,screen,true,false));assertTrue(gate.waitReason(2000).contains("29秒"));
        assertTrue(gate.waitReason(2000).contains("请求失败"));assertTrue(gate.eligible(31000,screen,true,false));
        gate.completed(32000,screen,true);assertFalse(gate.eligible(34000,screen,true,false));
        assertTrue(gate.waitReason(34000).contains("等待新内容"));
    }
    @Test public void requestedPurchaseRecheckBypassesOnlyTheAnalysisCacheAndWaitsFourSeconds(){
        TogetherWatchPolicy gate=new TogetherWatchPolicy();ScreenChangePolicy.Signature a=frame(0xeeeeee);
        assertFalse(gate.eligible(0,a,true,false,"shop"));assertTrue(gate.eligible(600,a,true,false,"shop"));gate.attempted(600,2);gate.completed(1000,a,true,true);
        assertFalse(gate.eligible(4999,a,true,false,"shop"));assertTrue(gate.eligible(5000,a,true,false,"shop"));
        assertFalse(gate.eligible(5000,a,false,false,"shop"));assertFalse(gate.eligible(5600,a,true,true,"shop"));assertTrue(gate.eligible(6200,a,true,false,"shop"));
        gate.completed(6300,a,true,false);assertFalse(gate.eligible(12000,a,true,false,"shop"));
    }
    @Test public void returningToAnAppRemembersRecentFramesAndRepliesWaitAFullInterval(){
        TogetherWatchPolicy gate=new TogetherWatchPolicy();ScreenChangePolicy.Signature a=frame(0xeeeeee),b=frame(0x445588);
        assertFalse(gate.eligible(0,a,true,false,"a"));assertTrue(gate.eligible(600,a,true,false,"a"));gate.attempted(600,3);gate.completed(10000,a,true);
        assertFalse(gate.eligible(10001,b,true,false,"a"));assertFalse(gate.eligible(12000,b,true,false,"a"));assertTrue(gate.eligible(13000,b,true,false,"a"));
        assertFalse(gate.eligible(14000,a,true,false,"b"));assertTrue(gate.eligible(14600,a,true,false,"b"));
        assertFalse(gate.eligible(15000,a,true,false,"a"));assertFalse(gate.eligible(15600,a,true,false,"a"));
        gate.reset();assertFalse(gate.eligible(16000,a,true,false,"a"));assertTrue(gate.eligible(16600,a,true,false,"a"));
    }
    private ScreenChangePolicy.Signature frame(int color){int[] pixels=new int[ScreenChangePolicy.COLUMNS*ScreenChangePolicy.ROWS];Arrays.fill(pixels,color);return new ScreenChangePolicy.Signature(640,1200,pixels);}
    @Test public void changedScreensMustSettleAndRepeatedScreensNeverTriggerAgain(){
        TogetherWatchPolicy gate=new TogetherWatchPolicy();ScreenChangePolicy.Signature first=frame(0xeeeeee),second=frame(0x5588aa);
        assertFalse(gate.eligible(0,first,true,false));assertFalse(gate.eligible(599,first,true,false));assertTrue(gate.eligible(600,first,true,false));
        gate.attempted(1200,8);gate.completed(1500,first,true);
        assertFalse(gate.eligible(20000,first,true,false));
        assertFalse(gate.eligible(20001,second,true,false));assertTrue(gate.eligible(21201,second,true,false));
        gate.attempted(21201,8);gate.completed(22000,second,true);
        assertFalse(gate.eligible(40000,first,true,false));assertFalse(gate.eligible(41200,first,true,false));
    }
    @Test public void continuousScrollDoesNotSendIntermediateScreens(){
        TogetherWatchPolicy gate=new TogetherWatchPolicy();
        for(int i=0;i<10;i++)assertFalse(gate.eligible(i*500,frame(i%2==0?0xeeeeee:0x555555),true,false));
        ScreenChangePolicy.Signature last=frame(0x555555);
        assertFalse(gate.eligible(5099,last,true,false));assertTrue(gate.eligible(5100,last,true,false));
    }
    @Test public void shortIntervalStillHonorsBusyLockBlackFramesAndErrorBackoff(){
        TogetherWatchPolicy gate=new TogetherWatchPolicy();ScreenChangePolicy.Signature first=frame(0xaaaaaa),second=frame(0x5588aa);
        assertFalse(gate.eligible(0,first,true,false));assertFalse(gate.eligible(600,first,true,true));assertTrue(gate.eligible(600,first,true,false));
        gate.attempted(1200,5);gate.completed(2000,first,false);
        assertFalse(gate.eligible(10000,first,true,false));assertTrue(gate.eligible(32000,first,true,false));
        gate.completed(32000,first,true);
        assertFalse(gate.eligible(33000,second,false,false));assertFalse(gate.eligible(34000,second,true,false));assertFalse(gate.eligible(34599,second,true,false));assertFalse(gate.eligible(35200,second,true,false));assertTrue(gate.eligible(37000,second,true,false));
        assertFalse(gate.eligible(36000,frame(0),true,false));
        gate.reset();assertFalse(gate.eligible(37000,first,true,false));assertTrue(gate.eligible(38200,first,true,false));
    }
    @Test public void lateSameAppScreensDoNotProduceObsoleteCommentary(){
        assertTrue(TogetherWatchPolicy.current(frame(0xeeeeee),frame(0xeeeeee)));
        assertFalse(TogetherWatchPolicy.current(frame(0xeeeeee),frame(0x5588aa)));
        assertFalse(TogetherWatchPolicy.current(frame(0xeeeeee),frame(0)));
        assertFalse(TogetherWatchPolicy.current(frame(0xeeeeee),null));
    }
    @Test public void shortRepliesKeepMeaningAndUnicodeWithoutAnotherRequest(){
        assertEquals("[SILENT]",TogetherWatchPolicy.brief(" [SILENT] "));
        assertEquals("这款规格更合适。",TogetherWatchPolicy.brief("这款规格更合适。"));
        String sentence="这份套餐主食和蔬菜搭配齐全，看起来适合一人用餐。";
        assertEquals(sentence,TogetherWatchPolicy.brief(sentence+"补充说明".repeat(30)));
        String clipped=TogetherWatchPolicy.brief("😀".repeat(60));
        assertEquals(50,clipped.codePointCount(0,clipped.length()));
        assertTrue(clipped.endsWith("…"));
        assertTrue(TogetherWatchPolicy.replyInstructions().contains("20–50字"));
    }
    @Test public void watchCadenceRemainsResponsiveThenReturnsToNormalOnStop(){
        CaptureCadence cadence=new CaptureCadence();for(int i=0;i<6;i++)cadence.processed(i*15000,false);assertEquals(30000,cadence.intervalMs());
        cadence.together(true);assertTrue(cadence.due(90000));assertEquals(1000,cadence.intervalMs());
        for(int i=0;i<6;i++)cadence.processed(90000+i*1000,false);assertEquals(2000,cadence.intervalMs());
        cadence.processed(97000,true);assertEquals(1000,cadence.intervalMs());
        cadence.together(false);assertEquals(8000,cadence.intervalMs());
        for(int seconds:new int[]{2,3,5,8,60})assertEquals(seconds,TogetherWatchPolicy.requireSeconds(seconds));
        for(int seconds:new int[]{0,1,61})try{TogetherWatchPolicy.requireSeconds(seconds);fail();}catch(IllegalArgumentException expected){}
    }
}
