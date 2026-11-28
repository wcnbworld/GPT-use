package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class BubbleTouchTest {
 @Test public void lightTapCloses(){BubbleTouch t=new BubbleTouch();t.down(20,20,100);t.move(22,22,8);assertTrue(t.tap(200,500));}
 @Test public void swipeReturningToStartNeverCloses(){BubbleTouch t=new BubbleTouch();t.down(20,20,100);t.move(20,80,8);t.move(20,20,8);assertFalse(t.tap(200,500));}
 @Test public void longPressDoesNotClose(){BubbleTouch t=new BubbleTouch();t.down(20,20,100);assertFalse(t.tap(700,500));}
}
