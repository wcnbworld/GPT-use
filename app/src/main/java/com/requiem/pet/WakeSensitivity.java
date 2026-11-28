package com.requiem.pet;
/** Offline keyword tuning; higher sensitivity trades recall for more false activations. */
final class WakeSensitivity {
    final String name; final float score,threshold; final int trailingBlanks;
    private WakeSensitivity(String name,float score,float threshold,int blanks){this.name=name;this.score=score;this.threshold=threshold;this.trailingBlanks=blanks;}
    static WakeSensitivity of(String name){
        if("careful".equals(name))return new WakeSensitivity(name,1.2f,0.35f,2);
        if("sensitive".equals(name))return new WakeSensitivity(name,2.0f,0.18f,1);
        if("balanced".equals(name))return new WakeSensitivity(name,1.6f,0.25f,1);
        throw new IllegalArgumentException("唤醒灵敏度无效");
    }
}
