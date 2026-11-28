package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class OverlayTouchOpacityTest {
    @Test public void opacityRespectsSystemTouchLimitWithoutDimmingLowerUserSettingsTwice(){
        assertEquals(.8f,OverlayTouchOpacity.effective(1,33,.8f,true),0);
        assertEquals(.5f,OverlayTouchOpacity.effective(.5f,33,.8f,true),0);
        assertEquals(.7f,OverlayTouchOpacity.effective(1,35,.7f,true),0);
        assertEquals(1,OverlayTouchOpacity.effective(1,30,.8f,true),0);
    }
    @Test public void clarityModeHonorsEverySliderValueWithoutSystemCap(){
        for(int sdk:new int[]{26,30,31,35})for(int percent=30;percent<=100;percent+=5){
            float value=percent/100f;
            assertEquals(value,OverlayTouchOpacity.effective(value,sdk,.8f,false),0);
        }
        assertEquals(1,OverlayTouchOpacity.effective(Float.NaN,35,.8f,false),0);
        assertEquals(1,OverlayTouchOpacity.effective(2,35,.8f,false),0);
        assertEquals(0,OverlayTouchOpacity.effective(-1,35,.8f,false),0);
    }
    @Test public void switchingModesRestoresRequestedOpacity(){
        assertEquals(.8f,OverlayTouchOpacity.effective(1,35,.8f,true),0);
        assertEquals(1,OverlayTouchOpacity.effective(1,35,.8f,false),0);
        assertEquals(.6f,OverlayTouchOpacity.effective(.6f,35,.8f,true),0);
        assertEquals(.6f,OverlayTouchOpacity.effective(.6f,35,.8f,false),0);
    }
    @Test public void invalidLimitsUseSafeFallbackAndUserOpacityIsBounded(){
        for(float maximum:new float[]{0,-1,2,Float.NaN,Float.POSITIVE_INFINITY})assertEquals(.8f,OverlayTouchOpacity.effective(1,33,maximum,true),0);
        assertEquals(0,OverlayTouchOpacity.effective(-1,33,.8f,true),0);assertEquals(.8f,OverlayTouchOpacity.effective(2,33,.8f,true),0);
    }
}
