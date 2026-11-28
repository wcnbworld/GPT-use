package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.requiem.pet.DepartureDeliveryPolicy.State.*;
/** Synthetic WGS84 routes exercise production distance/confirmation/display policies, not Android GPS. */
public class DepartureFlowTest {
 private static final long WALL=1800000000000L;
 private PlaceBook places(){PlaceBook b=new PlaceBook("");b.add("家",31.23,121.47,20.0,1,0);b.add("公司",31.25,121.50,20.0,2,1);return b;}
 private double distance(PlaceBook b,double northMeters){return b.nearest(31.23+northMeters/111195.0,121.47);}
 @Test public void realCoordinateRouteArmsThenConfirmsAndOnlyDeliveryStartsCooldown(){
  PlaceBook b=places();DeparturePolicy p=new DeparturePolicy(300,0);
  assertFalse(p.observe(distance(b,0),20,1000,WALL));assertTrue(p.armed());
  assertFalse(p.observe(distance(b,500),20,61000,WALL+60000));assertTrue(p.confirming());
  assertFalse(p.observe(distance(b,550),20,61000,WALL+61000));
  assertTrue(p.observe(distance(b,600),20,121000,WALL+120000));assertEquals(0,p.cooldownRemaining(WALL+120000));
  assertEquals(WAIT_UNLOCK,DepartureDeliveryPolicy.evaluate(true,121000,121000,121000,distance(b,600),20,300,false,true,false,false,false,false));assertEquals(0,p.cooldownRemaining(WALL+120000));
  assertEquals(READY,DepartureDeliveryPolicy.evaluate(true,121000,130000,130000,distance(b,600),20,300,true,true,false,false,false,false));
  // Only the actual successful bubble callback is permitted to make this call.
  p.delivered(WALL+129000);assertEquals(3*3600000L,p.cooldownRemaining(WALL+129000));
 }
 @Test public void insideAnySavedPlaceDoesNotCountAsOutsideAllPlaces(){PlaceBook b=places();DeparturePolicy p=new DeparturePolicy(300,0);assertFalse(p.observe(b.nearest(31.23,121.47),20,1000,WALL));assertFalse(p.observe(b.nearest(31.25,121.50),20,61000,WALL+60000));assertFalse(p.observe(b.nearest(31.25,121.50),20,121000,WALL+120000));assertTrue(p.armed());assertFalse(p.confirming());}
 @Test public void coldStartOutsideNeverInventsHavingJustLeftHome(){PlaceBook b=places();DeparturePolicy p=new DeparturePolicy(300,0);assertFalse(p.observe(distance(b,600),20,1000,WALL));assertFalse(p.observe(distance(b,700),20,121000,WALL+120000));assertFalse(p.armed());}
 @Test public void boundaryDriftReturnAndSecondDepartureDoNotProduceDuplicateReminders(){PlaceBook b=places();DeparturePolicy p=new DeparturePolicy(300,0);p.observe(distance(b,0),20,1000,WALL);p.observe(distance(b,500),20,61000,WALL+60000);assertTrue(p.observe(distance(b,600),20,121000,WALL+120000));assertEquals(WAIT_OUTSIDE,DepartureDeliveryPolicy.evaluate(true,121000,130000,130000,distance(b,310),40,300,true,true,false,false,false,false));p.observe(distance(b,0),20,140000,WALL+139000);assertTrue(p.armed());assertFalse(p.observe(distance(b,500),20,200000,WALL+199000));assertTrue(p.observe(distance(b,600),20,260000,WALL+259000));}
 @Test public void oldAndInaccurateSeedsCannotArmTheRoute(){PlaceBook b=places();assertFalse(DepartureFixPolicy.rejection(31.23,121.47,true,200,1000,1000,300,-1).isEmpty());assertFalse(DepartureFixPolicy.rejection(31.23,121.47,true,20,1000,200000,300,-1).isEmpty());DeparturePolicy p=new DeparturePolicy(300,0);assertFalse(p.observe(distance(b,600),20,210000,WALL));assertFalse(p.observe(distance(b,700),20,280000,WALL+70000));}
 @Test public void cooldownSurvivesSerializationOfTheDeliveryTimestamp(){DeparturePolicy first=new DeparturePolicy(300,0);first.delivered(WALL);DeparturePolicy restored=new DeparturePolicy(300,WALL);restored.observe(0,20,1000,WALL+60000);restored.observe(600,20,61000,WALL+120000);assertFalse(restored.observe(650,20,121000,WALL+180000));assertEquals(3*3600000L-180000,restored.cooldownRemaining(WALL+180000));}
}
