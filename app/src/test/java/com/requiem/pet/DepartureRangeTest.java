package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class DepartureRangeTest {
 @Test public void legacyThreeHundredMovesOnceAndOtherSavedRangesStay(){assertEquals(100,DepartureRange.resolve(300,false));for(int custom:new int[]{100,150,450,650,2000})assertEquals(custom,DepartureRange.resolve(custom,false));assertEquals(300,DepartureRange.resolve(300,true));}
 @Test public void hundredMeterRouteStillUsesAccuracyAndIndependentConfirmation(){DeparturePolicy p=new DeparturePolicy(100,0);assertFalse(p.observe(10,15,1000,1800000000000L));assertTrue(p.armed());assertFalse(p.observe(105,15,61000,1800000060000L));assertFalse(p.confirming());assertFalse(p.observe(125,15,121000,1800000120000L));assertTrue(p.observe(130,15,181000,1800000180000L));}
 @Test public void savedRangesDoNotChangeWhenMigrationMarkerIsMissing(){assertEquals(300,DepartureRange.resolveStored(300,true,false));assertEquals(650,DepartureRange.resolveStored(650,true,false));assertEquals(100,DepartureRange.resolveStored(100,false,false));}
}
