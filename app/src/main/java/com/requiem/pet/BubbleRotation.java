package com.requiem.pet;

/** Place in the character's upright coordinates, then rotate the complete bubble window. */
final class BubbleRotation {
    static final class Placement {
        final int x,y,pointer;final boolean pointsUp;
        Placement(int x,int y,int pointer,boolean up){this.x=x;this.y=y;this.pointer=pointer;this.pointsUp=up;}
    }
    static Placement place(int screenWidth,int screenHeight,int petX,int petY,int petWidth,int petHeight,
                           int bubbleWidth,int bubbleHeight,int angle,int gap,int inset){
        float[] a=PetRotation.logicalPoint(petX,petY,screenWidth,screenHeight,angle);
        float[] b=PetRotation.logicalPoint(petX+petWidth,petY+petHeight,screenWidth,screenHeight,angle);
        int x=Math.round(Math.min(a[0],b[0])),y=Math.round(Math.min(a[1],b[1]));
        int w=Math.round(Math.abs(a[0]-b[0])),h=Math.round(Math.abs(a[1]-b[1]));
        boolean swap=PetRotation.swaps(angle);
        int[] logical=BubblePlacement.calculate(swap?screenHeight:screenWidth,swap?screenWidth:screenHeight,x,y,w,h,bubbleWidth,bubbleHeight,gap);
        int px=logical[0],py=logical[1];
        switch(angle){
            case 90:px=screenWidth-logical[1]-bubbleHeight;py=logical[0];break;
            case 180:px=screenWidth-logical[0]-bubbleWidth;py=screenHeight-logical[1]-bubbleHeight;break;
            case 270:px=logical[1];py=screenHeight-logical[0]-bubbleWidth;break;
        }
        return new Placement(px,py,BubblePlacement.pointerX(x+w/2,logical[0],bubbleWidth,inset),BubblePlacement.pointsUp(logical[1],bubbleHeight,y,h));
    }
}
