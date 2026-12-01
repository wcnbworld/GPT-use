package com.requiem.pet;

final class WallpaperLayout {
 private WallpaperLayout(){}
 static float position(float screen,int percent){return screen*percent(percent)/100f;}
 static int percent(int value){return Math.max(0,Math.min(100,value));}
 static int size(int value){return Math.max(50,Math.min(150,value));}
}
