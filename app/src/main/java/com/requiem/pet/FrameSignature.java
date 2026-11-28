package com.requiem.pet;
import java.nio.ByteBuffer;
/** Bilinear 96x144 RGBA sampling without allocating a full-screen bitmap. */
final class FrameSignature {
    static ScreenChangePolicy.Signature read(ByteBuffer bytes,int width,int height,int rowStride,int pixelStride,int screenWidth,int screenHeight,int[] masks){
        long required=(long)(height-1)*rowStride+(long)(width-1)*pixelStride+(pixelStride>=4?4:3);
        if(width<1||height<1||screenWidth<1||screenHeight<1||pixelStride<3||rowStride<(long)width*pixelStride||required>bytes.remaining()||required<0)throw new IllegalArgumentException("Invalid RGBA plane");
        int cols=ScreenChangePolicy.COLUMNS,rows=ScreenChangePolicy.ROWS,base=bytes.position();int[] colors=new int[cols*rows];
        for(int row=0;row<rows;row++)for(int col=0;col<cols;col++){
            boolean masked=false;
            for(int i=0;i+3<masks.length;i+=4)if((col+1)*(long)screenWidth/cols>=masks[i]&&col*(long)screenWidth/cols<=masks[i+2]&&(row+1)*(long)screenHeight/rows>=masks[i+1]&&row*(long)screenHeight/rows<=masks[i+3]){masked=true;break;}
            int index=row*cols+col;if(masked){colors[index]=ScreenChangePolicy.MASKED;continue;}
            int red=0,green=0,blue=0;
            for(int dy=0;dy<3;dy++)for(int dx=0;dx<3;dx++){
                float x=Math.max(0,Math.min(width-1,(col*3+dx+0.5f)*width/(cols*3)-0.5f));
                float y=Math.max(0,Math.min(height-1,(row*3+dy+0.5f)*height/(rows*3)-0.5f));
                int left=(int)x,top=(int)y,right=Math.min(width-1,left+1),bottom=Math.min(height-1,top+1);float fx=x-left,fy=y-top;
                int a=base+top*rowStride+left*pixelStride,b=base+top*rowStride+right*pixelStride,c=base+bottom*rowStride+left*pixelStride,d=base+bottom*rowStride+right*pixelStride;
                int alpha=pixelStride>=4?channel(bytes,a+3,b+3,c+3,d+3,fx,fy):255;
                red+=visible(channel(bytes,a,b,c,d,fx,fy),alpha);green+=visible(channel(bytes,a+1,b+1,c+1,d+1,fx,fy),alpha);blue+=visible(channel(bytes,a+2,b+2,c+2,d+2,fx,fy),alpha);
            }
            colors[index]=((red/9)<<16)|((green/9)<<8)|(blue/9);
        }
        return new ScreenChangePolicy.Signature(width,height,colors);
    }
    private static int visible(int premultiplied,int alpha){return alpha==255?premultiplied:alpha==0?0:Math.min(255,Math.round(premultiplied*255f/alpha));}
    private static int channel(ByteBuffer bytes,int a,int b,int c,int d,float x,float y){
        return Math.round(((bytes.get(a)&255)*(1-x)+(bytes.get(b)&255)*x)*(1-y)+((bytes.get(c)&255)*(1-x)+(bytes.get(d)&255)*x)*y);
    }
}
