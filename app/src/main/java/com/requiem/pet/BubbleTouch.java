package com.requiem.pet;
final class BubbleTouch {
 private float x,y; private long time;private boolean moved;
 void down(float x,float y,long time){this.x=x;this.y=y;this.time=time;moved=false;}
 void move(float x,float y,int slop){if(Math.hypot(x-this.x,y-this.y)>slop)moved=true;}
 boolean tap(long now,long max){return !moved&&now-time>=0&&now-time<max;}
}
