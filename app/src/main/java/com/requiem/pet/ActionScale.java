package com.requiem.pet;
final class ActionScale {
 static int require(int value){if(value<50||value>200)throw new IllegalArgumentException("素材大小需要50%–200%");return value;}
 static String sourcePack(boolean material,String rendered,String selected){return material&&Appearance.valid(rendered)?rendered:Appearance.normalize(selected);}
 static int displayed(boolean material,int sourcePercent){return material?require(sourcePercent):100;}
 static int viewport(int base,int percent){return Math.max(1,(int)Math.ceil(base*Math.max(100,require(percent))/100d));}
 static int centeredOrigin(int origin,int before,int after){return origin+(before-after)/2;}
}
