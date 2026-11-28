package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class DepartureFixPolicyTest {
 private String reject(double lat,double lon,boolean has,double accuracy,long stamp,long now,long last){return DepartureFixPolicy.rejection(lat,lon,has,accuracy,stamp,now,300,last);}
 @Test public void validFreshPositionIsAcceptedAtTheTwoMinuteBoundary(){assertEquals("",reject(31.23,121.47,true,20,1000,121000,-1));assertTrue(reject(31.23,121.47,true,20,1000,121001,-1).contains("过期"));}
 @Test public void inaccurateAndMissingAccuracyNeverRefreshLocationFreshness(){assertTrue(reject(31.23,121.47,false,0,1000,1000,-1).contains("精度"));assertTrue(reject(31.23,121.47,true,101,1000,1000,-1).contains("精度不足"));assertTrue(reject(31.23,121.47,true,-1,1000,1000,-1).contains("精度"));assertTrue(reject(31.23,121.47,true,Double.NaN,1000,1000,-1).contains("精度"));}
 @Test public void invalidCoordinatesDoNotReachThePlaceStoreOrStopMonitoring(){for(double lat:new double[]{91,-91,Double.NaN,Double.POSITIVE_INFINITY})assertTrue(reject(lat,121,true,20,1,1,-1).contains("坐标"));assertTrue(reject(31,181,true,20,1,1,-1).contains("坐标"));}
 @Test public void duplicateProviderReportsAreNotIndependentDepartureFixes(){assertTrue(reject(31.23,121.47,true,20,1000,2000,1000).contains("重复"));assertTrue(reject(31.23,121.47,true,20,999,2000,1000).contains("重复"));assertEquals("",reject(31.23,121.47,true,20,1001,2000,1000));}
 @Test public void futureNegativeTimeAndSmallRadiusAreHandled(){assertTrue(reject(31,121,true,20,2001,2000,-1).contains("时间"));assertTrue(reject(31,121,true,20,-1,2000,-1).contains("时间"));assertFalse(DepartureFixPolicy.rejection(31,121,true,76,1,1,150,-1).isEmpty());}
}
