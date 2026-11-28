package com.requiem.pet;
final class PhoneSwipe {
    static float[] points(String direction,float w,float h){
        if(w<=0||h<=0)throw new IllegalArgumentException("屏幕尺寸不可用");
        switch(direction){
            case "up":return new float[]{w*.5f,h*.72f,w*.5f,h*.28f};
            case "down":return new float[]{w*.5f,h*.28f,w*.5f,h*.72f};
            case "left":return new float[]{w*.72f,h*.5f,w*.28f,h*.5f};
            case "right":return new float[]{w*.28f,h*.5f,w*.72f,h*.5f};
            default:throw new IllegalArgumentException("滑动方向无效");
        }
    }
}
