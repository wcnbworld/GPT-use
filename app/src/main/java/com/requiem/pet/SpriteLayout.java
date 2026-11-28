package com.requiem.pet;

/** Equal grid cells; integer boundaries preserve the final row/column on uneven images. */
final class SpriteLayout {
    final int columns,rows,count,first;
    SpriteLayout(int columns,int rows,int count,int width,int height) {
        this(columns,rows,count,width,height,0);
    }
    SpriteLayout(int columns,int rows,int count,int width,int height,int first) {
        long cells=(long)columns*rows;
        if(columns<1||rows<1||columns>width||rows>height||count<1||count>512||first<0||(long)first+count>cells)throw new IllegalArgumentException("行列必须适合图片，帧数 1–512 且不超过网格数量");
        this.columns=columns;this.rows=rows;this.count=count;this.first=first;
    }
    int[] rect(int index,int width,int height) {
        if(index<0||index>=count)throw new IllegalArgumentException("帧序号无效");
        long actual=(long)first+index;int x=(int)(actual%columns),y=(int)(actual/columns);
        return new int[]{(int)((long)x*width/columns),(int)((long)y*height/rows),(int)((long)(x+1)*width/columns),(int)((long)(y+1)*height/rows)};
    }
    static int[] guess(String name,int width,int height,int[] pixels) {
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:^|[^0-9])(\\d{1,6})[xX×](\\d{1,6})(?:[^0-9]|$)").matcher(name==null?"":name);
        if(m.find()) {int c=Integer.parseInt(m.group(1)),r=Integer.parseInt(m.group(2));if(c>0&&r>0&&(long)c*r>0&&c<=width&&r<=height)return new int[]{c,r};}
        if(pixels!=null&&pixels.length==(long)width*height) {
            int c=bands(pixels,width,height,true),r=bands(pixels,width,height,false);
            if(c>0&&r>0&&(long)c*r>1)return new int[]{c,r};
        }
        if(width>height&&width%height==0)return new int[]{width/height,1};
        if(height>width&&height%width==0)return new int[]{1,height/width};
        return new int[]{1,1};
    }
    private static int bands(int[] pixels,int width,int height,boolean columns) {
        int length=columns?width:height,cross=columns?height:width,bands=0;boolean previous=false;
        int min=Integer.MAX_VALUE,max=0,start=0;
        for(int a=0;a<=length;a++) {
            boolean visible=false;
            if(a<length)for(int b=0;b<cross;b++)if((pixels[columns?b*width+a:a*width+b]>>>24)>16){visible=true;break;}
            if(visible&&!previous){bands++;start=a;}
            if(!visible&&previous){min=Math.min(min,a-start);max=Math.max(max,a-start);}
            previous=visible;
        }
        return bands>1 && max>0 && min>=max*.7 ? bands : 1;
    }
}
