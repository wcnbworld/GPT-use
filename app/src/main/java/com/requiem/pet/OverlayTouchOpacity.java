package com.requiem.pet;

/** Android 12+ blocks cross-app touches behind an untrusted overlay above this opacity. */
final class OverlayTouchOpacity {
    static float effective(float requested,int sdk,float maximum,boolean touchThrough){
        float value=Float.isFinite(requested)?Math.max(0,Math.min(1,requested)):1;
        if(!touchThrough||sdk<31)return value;
        float limit=Float.isFinite(maximum)&&maximum>0&&maximum<=1?maximum:0.8f;
        return Math.min(value,limit);
    }
}
