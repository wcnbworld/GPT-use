package com.requiem.pet;
/** Shared validation for real callbacks and synthetic route tests. */
final class DepartureFixPolicy {
 static String rejection(double lat,double lon,boolean hasAccuracy,double accuracy,long stamp,long now,int radius,long lastStamp){
  if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)return "定位坐标无效，已忽略";
  if(!hasAccuracy||!Double.isFinite(accuracy)||accuracy<0)return "定位缺少有效精度，已忽略";
  if(accuracy>Math.min(100,radius/2.0))return "定位精度不足（约"+Math.round(accuracy)+"米），等待更准确位置";
  if(stamp<0||stamp>now||now-stamp>120000)return "收到的位置已过期或时间异常，等待新定位";
  if(stamp<=lastStamp)return "收到重复或更早的位置，未重复计数";
  return "";
 }
}
