package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class WalkMotionTest {
 @Test public void smoothEvenForEightFrameArtwork(){WalkMotion m=new WalkMotion();assertEquals(0,m.advance(1000,100,24));int total=0;for(int i=1;i<=30;i++){int step=m.advance(1000+i*33,100-total,24);assertTrue(step<=1);total+=step;}assertEquals(23,total);}
 @Test public void loadingDelayDoesNotJump(){WalkMotion m=new WalkMotion();assertEquals(0,m.advance(60000,100,72));assertEquals(2,m.advance(60033,100,72));}
 @Test public void longStallIsBounded(){WalkMotion m=new WalkMotion();m.advance(0,100,60);assertEquals(6,m.advance(5000,100,60));}
 @Test public void directionAndRemainingAreRespected(){WalkMotion m=new WalkMotion();m.advance(0,-2,100);assertEquals(-2,m.advance(100,-2,100));}
 @Test public void resetDropsFractionAndClock(){WalkMotion m=new WalkMotion();m.advance(0,100,24);m.advance(20,100,24);m.reset();assertEquals(0,m.advance(5000,100,24));assertEquals(0,m.advance(5020,100,24));}
 @Test public void clockRollbackDoesNotMove(){WalkMotion m=new WalkMotion();m.advance(100,100,50);assertEquals(0,m.advance(90,100,50));}
 @Test public void cadenceDoesNotChangeSpeed(){for(int tick:new int[]{10,20,50}){WalkMotion m=new WalkMotion();m.advance(0,1000,60);int total=0;for(int t=tick;t<=1000;t+=tick)total+=m.advance(t,1000-total,60);assertEquals(60,total);}}
}
