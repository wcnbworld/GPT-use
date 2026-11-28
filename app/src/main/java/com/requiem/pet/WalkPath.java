package com.requiem.pet;

/** Short wandering steps end inside the screen; movement stops with the animation. */
final class WalkPath {
    static int margin(int maximum,int petWidth){return Math.max(0,Math.min(Math.max(1,petWidth/5),Math.max(0,maximum)/8));}
    static int displacement(int x,int maximum,int petWidth,int direction,double random){
        if(maximum<=0)return 0;
        x=Math.max(0,Math.min(x,maximum));int margin=margin(maximum,petWidth);
        int room=direction==0?x-margin:maximum-margin-x;
        if(room<=0)return 0;
        double fraction=Math.max(0,Math.min(1,random));
        int length=Math.max(1,(int)Math.round(Math.min(petWidth*1.15,maximum*.4)*(.35+.65*fraction)));
        return (direction==0?-1:1)*Math.min(length,room);
    }
}
