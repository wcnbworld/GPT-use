package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class WalkPathTest {
    @Test public void centerWalksStopBeforeEitherEdge(){for(int direction=0;direction<2;direction++)for(double random:new double[]{0,.5,1}){int movement=WalkPath.displacement(400,800,160,direction,random);assertTrue(Math.abs(movement)>0);assertTrue(Math.abs(movement)<400);int target=400+movement;assertTrue(target>=WalkPath.margin(800,160));assertTrue(target<=800-WalkPath.margin(800,160));assertEquals(direction==0?-1:1,Integer.signum(movement));}}
    @Test public void availableDistanceClampsWithoutLeavingScreen(){for(int max:new int[]{1,8,100,800})for(int x=0;x<=max;x++)for(int direction=0;direction<2;direction++){int target=x+WalkPath.displacement(x,max,160,direction,1);assertTrue(target>=0&&target<=max);}}
    @Test public void walksFromEdgesOnlyMoveInwards(){assertEquals(0,WalkPath.displacement(0,800,160,0,.5));assertTrue(WalkPath.displacement(0,800,160,1,.5)>0);assertTrue(WalkPath.displacement(800,800,160,0,.5)<0);assertEquals(0,WalkPath.displacement(800,800,160,1,.5));assertEquals(0,WalkPath.displacement(0,0,160,1,.5));}
    @Test public void randomnessChangesShortDistance(){assertTrue(WalkPath.displacement(400,800,160,1,0)<WalkPath.displacement(400,800,160,1,1));}
}
