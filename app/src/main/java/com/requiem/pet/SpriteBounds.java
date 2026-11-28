package com.requiem.pet;

/** Content-based crops: transparent canvas padding must not become the pet's head. */
final class SpriteBounds {
    /** A clip-wide normalized anchor prevents swinging limbs from moving its canvas. */
    static float[] motionAnchor(int[][] frames){
        if(frames.length==0)return new float[]{0,1};
        float left=1,right=0;
        for(int[] frame:frames){left=Math.min(left,frame[1]/(float)frame[0]);right=Math.max(right,frame[2]/(float)frame[0]);}
        return new float[]{left,right};
    }
    static int[] occupied(int width,int height,int[] pixels) {
        return occupied(width,pixels,0,0,width,height);
    }
    private static int[] occupied(int width,int[] pixels,int left,int top,int right,int bottom) {
        int l=right,t=bottom,r=left,b=top;
        for(int y=top;y<bottom;y++)for(int x=left;x<right;x++)if((pixels[y*width+x]>>>24)>16){l=Math.min(l,x);t=Math.min(t,y);r=Math.max(r,x+1);b=Math.max(b,y+1);}
        return r>l&&b>t?new int[]{l,t,r,b}:null;
    }
    static int[] edge(int width,int height,int[] pixels,int visibleHeight) {
        int[] body=occupied(width,height,pixels);if(body==null)return null;
        return occupied(width,pixels,body[0],body[1],body[2],Math.min(body[3],body[1]+Math.max(1,visibleHeight)));
    }
    /** Tight rotated alpha bounds, with horizontal bounds limited to visible rows. */
    static float[] rotated(int width,int[] pixels,int[] crop,float angle,float visibleHeight) {
        double radians=Math.toRadians(angle),c=Math.cos(radians),s=Math.sin(radians);
        float radius=(float)((Math.abs(c)+Math.abs(s))/2),cx=(crop[0]+crop[2])/2f,cy=(crop[1]+crop[3])/2f;
        float minY=Float.POSITIVE_INFINITY,maxY=Float.NEGATIVE_INFINITY,firstY=Float.NaN;
        for(int y=crop[1];y<crop[3];y++)for(int x=crop[0];x<crop[2];x++)if((pixels[y*width+x]>>>24)>16){
            float ry=(float)(s*(x+.5f-cx)+c*(y+.5f-cy));if(Float.isNaN(firstY))firstY=ry;minY=Math.min(minY,ry-radius);maxY=Math.max(maxY,ry+radius);
        }
        float centerY=(minY+maxY)/2,minX=Float.POSITIVE_INFINITY,maxX=Float.NEGATIVE_INFINITY;
        float[] dx={(float)((-c+s)/2),(float)((c+s)/2),(float)((c-s)/2),(float)((-c-s)/2)};
        float[] dy={(float)((-s-c)/2),(float)((s-c)/2),(float)((s+c)/2),(float)((-s+c)/2)};
        for(int attempt=0;attempt<2;attempt++){
            for(int y=crop[1];y<crop[3];y++)for(int x=crop[0];x<crop[2];x++)if((pixels[y*width+x]>>>24)>16){
                float ry=(float)(s*(x+.5f-cx)+c*(y+.5f-cy));
                if(ry+radius<centerY-visibleHeight/2||ry-radius>centerY+visibleHeight/2)continue;
                float rx=(float)(c*(x+.5f-cx)-s*(y+.5f-cy));
                float low=centerY-visibleHeight/2,high=centerY+visibleHeight/2;
                if(ry-radius>=low&&ry+radius<=high){minX=Math.min(minX,rx-radius);maxX=Math.max(maxX,rx+radius);continue;}
                // Intersect each rotated pixel cell with the visible vertical band.
                for(int n=0;n<4;n++){
                    float ax=rx+dx[n],ay=ry+dy[n],bx=rx+dx[(n+1)%4],by=ry+dy[(n+1)%4];
                    if(ay>=low&&ay<=high){minX=Math.min(minX,ax);maxX=Math.max(maxX,ax);}
                    if(ay!=by)for(int boundary=0;boundary<2;boundary++){
                        float line=boundary==0?low:high;
                        if(line<Math.min(ay,by)||line>Math.max(ay,by))continue;
                        float px=ax+(bx-ax)*(line-ay)/(by-ay);minX=Math.min(minX,px);maxX=Math.max(maxX,px);
                    }
                }
            }
            if(Float.isFinite(minX))break;
            centerY=firstY;
        }
        float half=(maxY-minY)/2;
        return new float[]{minX,centerY-half,maxX,centerY+half};
    }
    static int[] head(int width,int height,int[] pixels,boolean normal) {
        int[] body=occupied(width,height,pixels);if(body==null)return null;
        int bottom=Math.min(body[3],body[1]+Math.max(1,Math.round((body[3]-body[1])*(normal?.28f:.64f))));
        return occupied(width,pixels,body[0],body[1],body[2],bottom);
    }
}
