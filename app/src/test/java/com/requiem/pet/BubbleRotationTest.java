package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class BubbleRotationTest {
    @Test public void uprightKeepsExistingPlacementAndPointer(){
        BubbleRotation.Placement p=BubbleRotation.place(1080,1920,240,500,120,132,250,100,0,8,20);
        assertEquals(175,p.x);assertEquals(392,p.y);assertEquals(125,p.pointer);assertFalse(p.pointsUp);
    }
    @Test public void quarterTurnPlacesBubbleAtRotatedTopOfCharacter(){
        BubbleRotation.Placement p=BubbleRotation.place(1000,1600,400,600,140,100,250,100,90,8,20);
        assertEquals(548,p.x);assertEquals(525,p.y);assertEquals(125,p.pointer);assertFalse(p.pointsUp);
        p=BubbleRotation.place(1000,1600,400,600,140,100,250,100,270,8,20);
        assertEquals(292,p.x);assertEquals(525,p.y);assertFalse(p.pointsUp);
    }
    @Test public void upsideDownPlacesBubbleBelowPhysicalCharacter(){
        BubbleRotation.Placement p=BubbleRotation.place(1000,1600,400,600,100,140,250,100,180,8,20);
        assertEquals(325,p.x);assertEquals(748,p.y);assertFalse(p.pointsUp);
    }
    @Test public void allRotationsAndEdgesKeepFullWindowOnScreen(){
        for(int angle:new int[]{0,90,180,270})for(int x:new int[]{0,500,900})for(int y:new int[]{0,800,1460}){
            BubbleRotation.Placement p=BubbleRotation.place(1000,1600,x,y,100,140,250,150,angle,8,20);
            int width=PetRotation.swaps(angle)?150:250,height=PetRotation.swaps(angle)?250:150;
            assertTrue(p.x>=0);assertTrue(p.y>=0);assertTrue(p.x+width<=1000);assertTrue(p.y+height<=1600);assertTrue(p.pointer>=20&&p.pointer<=230);
        }
    }
}
