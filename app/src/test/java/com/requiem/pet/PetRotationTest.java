package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class PetRotationTest {
    @Test public void characterCounterRotatesWithoutChangingScreen(){
        assertEquals(0,PetRotation.fromSensor(0,0));assertEquals(270,PetRotation.fromSensor(90,0));
        assertEquals(180,PetRotation.fromSensor(180,0));assertEquals(90,PetRotation.fromSensor(270,0));assertEquals(0,PetRotation.fromSensor(359,90));
    }
    @Test public void deadBandPreventsBoundaryJitter(){
        assertEquals(0,PetRotation.fromSensor(44,0));assertEquals(0,PetRotation.fromSensor(59,0));assertEquals(270,PetRotation.fromSensor(60,0));
        assertEquals(270,PetRotation.fromSensor(40,270));assertEquals(0,PetRotation.fromSensor(30,270));assertEquals(90,PetRotation.fromSensor(-1,90));
    }
    @Test public void rotatedWindowSwapsDimensionsOnlyAtQuarterTurns(){assertFalse(PetRotation.swaps(0));assertTrue(PetRotation.swaps(90));assertFalse(PetRotation.swaps(180));assertTrue(PetRotation.swaps(270));}
    @Test public void walkingUsesCharacterAxisAtEveryAngle(){
        assertEquals(5,PetRotation.walkX(5,0));assertEquals(0,PetRotation.walkY(5,0));
        assertEquals(0,PetRotation.walkX(5,90));assertEquals(5,PetRotation.walkY(5,90));
        assertEquals(-5,PetRotation.walkX(5,180));assertEquals(0,PetRotation.walkY(5,180));
        assertEquals(0,PetRotation.walkX(5,270));assertEquals(-5,PetRotation.walkY(5,270));
        for(int angle:new int[]{0,90,180,270})assertEquals(-5,PetRotation.walkX(-5,angle)*PetRotation.walkX(1,angle)+PetRotation.walkY(-5,angle)*PetRotation.walkY(1,angle));
    }
    @Test public void walkingBoundsMatchCharacterLeftAndRight(){
        assertEquals(900,PetRotation.walkRange(1000,1600,100,140,0));
        assertEquals(1500,PetRotation.walkRange(1000,1600,140,100,90));
        assertEquals(0,PetRotation.walkPosition(0,0,1500,90));
        assertEquals(0,PetRotation.walkPosition(0,1500,1500,270));
        assertEquals(1500,PetRotation.walkPosition(0,0,1500,270));
        assertEquals(900,PetRotation.walkPosition(0,0,900,180));
        assertEquals(0,PetRotation.walkRange(100,100,200,200,90));
    }
    @Test public void rotatedAlphaHitTestsMapToOriginalCharacter(){
        assertArrayEquals(new float[]{20,70},PetRotation.logicalPoint(70,20,140,100,90),0.001f);
        assertArrayEquals(new float[]{20,70},PetRotation.logicalPoint(80,70,100,140,180),0.001f);
        assertArrayEquals(new float[]{20,70},PetRotation.logicalPoint(70,80,140,100,270),0.001f);
        assertArrayEquals(new float[]{20,70},PetRotation.logicalPoint(20,70,100,140,0),0.001f);
    }
}
