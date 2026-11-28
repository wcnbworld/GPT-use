package com.requiem.pet;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class WakeAudioPolicyTest {
 @Test public void bluetoothPlaybackOnlyNeverCountsAsHeadsetMicrophone(){assertFalse(WakeAudioPolicy.bluetooth(8));assertFalse(WakeAudioPolicy.bluetooth(27));assertTrue(WakeAudioPolicy.bluetooth(7));assertTrue(WakeAudioPolicy.bluetooth(26));assertEquals(-1,WakeAudioPolicy.choose(Arrays.asList(new WakeAudioPolicy.Device(1,8,false),new WakeAudioPolicy.Device(2,27,false)),1));}
 @Test public void chooseCommunicationSinkRatherThanPassingInputToModernApi(){assertEquals(4,WakeAudioPolicy.choose(Arrays.asList(new WakeAudioPolicy.Device(1,7,true),new WakeAudioPolicy.Device(4,7,false)),-1));assertEquals(-1,WakeAudioPolicy.choose(Arrays.asList(new WakeAudioPolicy.Device(1,7,true)),1));}
 @Test public void activeBluetoothSelectionIsStableAndBleIsAvailableWhenNoSelection(){List<WakeAudioPolicy.Device> devices=Arrays.asList(new WakeAudioPolicy.Device(1,7,false),new WakeAudioPolicy.Device(2,26,false));assertEquals(1,WakeAudioPolicy.choose(devices,1));assertEquals(2,WakeAudioPolicy.choose(devices,-1));}
 @Test public void ownCommunicationModeIsAllowedButCallsAndOtherAppsAreNot(){assertTrue(WakeAudioPolicy.allowedMode(0,false));assertTrue(WakeAudioPolicy.allowedMode(3,true));assertFalse(WakeAudioPolicy.allowedMode(3,false));assertFalse(WakeAudioPolicy.allowedMode(2,true));assertFalse(WakeAudioPolicy.allowedMode(1,true));}
 @Test public void narrowbandScoResamplesToModelRateWithoutOverflowOrUsingOldBufferTail(){short[] in=new short[1600],out=new short[1600];Arrays.fill(in,0,800,(short)32767);Arrays.fill(in,800,1600,(short)-32768);assertEquals(800,WakeAudioPolicy.frame(8000));assertEquals(1600,WakeAudioPolicy.modelPcm(in,8000,out).length);for(short v:out)assertEquals(32767,v);assertSame(in,WakeAudioPolicy.modelPcm(in,16000,out));in[0]=-32768;in[1]=32767;assertEquals(-32768,WakeAudioPolicy.modelPcm(in,8000,out)[0]);assertEquals(0,out[1]);}
 @Test public void validateWakeBeforeReleasingOwnedRouteAndThenRejectDuplicateAudio(){WakePolicy wake=new WakePolicy();int token=wake.update(WakeAudioPolicy.allowedMode(3,true),0);assertTrue(wake.hit(token,1));assertFalse(wake.hit(token,2));assertEquals(-1,wake.update(WakeAudioPolicy.allowedMode(0,false),3));assertTrue(wake.update(true,8001)>=0);}
}
