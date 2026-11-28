package com.requiem.pet;

/** Rotate only the character inside a fixed screen, with a dead band between directions. */
final class PetRotation {
    static int fromSensor(int degrees,int previous){
        if(degrees<0||degrees>=360)return previous;
        int nearest=((degrees+45)/90*90)%360;
        int distance=Math.abs(degrees-nearest);distance=Math.min(distance,360-distance);
        return distance<=30?(360-nearest)%360:previous;
    }
    static boolean swaps(int angle){return angle==90||angle==270;}
    static int walkX(int distance,int angle){return angle==0?distance:angle==180?-distance:0;}
    static int walkY(int distance,int angle){return angle==90?distance:angle==270?-distance:0;}
    static int walkRange(int screenWidth,int screenHeight,int width,int height,int angle){return Math.max(0,swaps(angle)?screenHeight-height:screenWidth-width);}
    static int walkPosition(int x,int y,int range,int angle){int position=swaps(angle)?y:x;return angle==180||angle==270?range-position:position;}
    static float[] logicalPoint(float x,float y,int width,int height,int angle){
        switch(angle){
            case 90:return new float[]{y,width-x};
            case 180:return new float[]{width-x,height-y};
            case 270:return new float[]{height-y,x};
            default:return new float[]{x,y};
        }
    }
}
