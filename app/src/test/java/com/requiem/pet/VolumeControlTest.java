package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class VolumeControlTest {
 private static final class Audio implements VolumeControl.Audio {int current=5,sets,minimum;boolean fixed,refuse;String written="";public int min(String s){return minimum;}public int max(String s){return 15;}public int get(String s){return current;}public boolean fixed(){return fixed;}public void set(String s,int n){sets++;written=s;if(!refuse)current=n;}}
 @Test public void settingHalfUsesRealDeviceScaleAndReportsActualQuantizedLevel(){Audio a=new Audio();String reply=VolumeControl.apply(new VolumeCommand("media","percent",50),a);assertEquals(8,a.current);assertEquals("media",a.written);assertTrue(reply.contains("8/15"));assertTrue(reply.contains("53%"));}
 @Test public void stepClampsAtLimitsAndDoesNotClaimAnotherChange(){Audio a=new Audio();a.current=15;String r=VolumeControl.apply(new VolumeCommand("media","step",1),a);assertEquals(0,a.sets);assertTrue(r.contains("已是"));a.current=0;VolumeControl.apply(new VolumeCommand("media","step",-2),a);assertEquals(0,a.current);}
 @Test public void specificStreamsStaySeparate(){for(String s:new String[]{"media","ring","notification","alarm"}){Audio a=new Audio();VolumeControl.apply(new VolumeCommand(s,"step",-1),a);assertEquals(s,a.written);assertEquals(4,a.current);}}
 @Test public void fixedAndRefusedDevicesNeverProduceSuccessReceipts(){Audio a=new Audio();a.fixed=true;assertTrue(VolumeControl.apply(new VolumeCommand("media","step",1),a).contains("固定音量"));assertEquals(0,a.sets);a.fixed=false;a.refuse=true;String r=VolumeControl.apply(new VolumeCommand("media","step",1),a);assertTrue(r.contains("尚未"));assertTrue(r.contains("5/15"));}
 @Test public void deviceMinimumDoesNotBecomeAFakeZeroPercent(){Audio a=new Audio();a.minimum=2;String r=VolumeControl.apply(new VolumeCommand("alarm","percent",0),a);assertEquals(2,a.current);assertTrue(r.contains("13%"));assertTrue(r.contains("最低为2格"));}
 @Test public void outOfRangeAbsoluteLevelDoesNotChangeThePhone(){Audio a=new Audio();assertTrue(VolumeControl.apply(new VolumeCommand("ring","level",30),a).contains("未修改"));assertEquals(0,a.sets);}
}
