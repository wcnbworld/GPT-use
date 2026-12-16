package com.requiem.pet;

import android.graphics.*;
import java.util.*;

final class GameTrRegions {
    volatile String description="等待定位字幕";
    private final List<Rect> boxes=new ArrayList<>();
    private int width,height;
    private long refresh;
    private boolean partial;
    private byte[] strokes;
    private String key="";
    long refreshAt() { return !partial || boxes.isEmpty()?0:refresh; }
    void reset() { width=0; partial=false; boxes.clear(); strokes=null; description="等待定位字幕"; }

    Rect search(GameTrSession s, Bitmap b,long now,boolean forced) {
        int w=b.getWidth(), h=b.getHeight();
        if(width!=w || height!=h) {
            reset();
            width=w; height=h;
            key=s.regionKey(w,h);
            String saved=s.store==null || key.isEmpty()?null:s.store.get(key);
            if(saved!=null) for(String row:saved.split(";")) {
                Rect r=Rect.unflattenFromString(row);
                if(r!=null && r.intersect(0,0,w,h)) boxes.add(r);
            }
            refresh=now+5000;
        }
        if(forced || now>=refresh || boxes.isEmpty()) return null;
        Rect area=new Rect();
        for(Rect box:boxes) {
            Rect pad=new Rect(box);
            int row=Math.min(h/10,Math.max(20,box.height()));
            pad.inset(-Math.max(w/8,box.width()/3),-row);
            pad.bottom+=row*2;
            area.union(pad);
        }
        if(!area.intersect(0,0,w,h) || area.width()*area.height()>.78*w*h) return null;
        partial=true;
        return area;
    }
    boolean missing(List<Rect> lines,Rect crop) {
        if(!boxes.isEmpty()) {
            boolean anyFound=false;
            for(Rect r:boxes) {
                for(Rect line:lines) if(Rect.intersects(line,r)) { anyFound=true; break; }
                if(anyFound) break;
            }
            if(!anyFound) return true;
        }
        for(Rect line:lines) if(line.bottom>=crop.bottom-5 || line.left<=crop.left+4 ||
            line.right>=crop.right-4 || line.top<=crop.top+4) return true;
        return false;
    }
    // Compare local gradients instead of RGB to tolerate changing illumination.
    boolean stable(Bitmap b,Rect area) {
        byte[] grid=new byte[96*48];
        int n=0,diff=0,edges=0;
        for(int y=0;y<48;y++) for(int x=0;x<96;x++) {
            int px=area.left+x*area.width()/96, py=area.top+y*area.height()/48;
            int a=Color.green(b.getPixel(px,py));
            int d=Math.abs(a-Color.green(b.getPixel(Math.min(width-1,px+2),py)));
            byte bit=(byte)(d>24?1:0);
            grid[n]=bit;
            if(bit!=0) edges++;
            if(strokes!=null && grid[n]!=strokes[n]) diff++;
            n++;
        }
        boolean same=strokes!=null && edges>=8 && diff<=2;
        if(!same) strokes=grid;
        return same;
    }
    void update(GameTrSession s,List<Rect> lines,long now,boolean full) {
        if(full) { partial=false; refresh=now+5000; strokes=null; }
        boxes.clear();
        for(Rect line:lines) {
            Rect merged=new Rect(line);
            for(Iterator<Rect> it=boxes.iterator();it.hasNext();) {
                Rect old=it.next(), around=new Rect(old);
                around.inset(-width/18,-line.height());
                if(Rect.intersects(around,merged)) { merged.union(old); it.remove(); }
            }
            boxes.add(merged);
        }
        boxes.sort((a,b)->Integer.compare(b.width()*b.height(),a.width()*a.height()));
        while(boxes.size()>4) boxes.remove(4);
        StringBuilder out=new StringBuilder();
        for(Rect r:boxes) out.append(r.flattenToString()).append(';');
        description=boxes.isEmpty()?"全屏查找":boxes.size()+" 个区域 · "+out;
        if(full && !key.isEmpty() && !boxes.isEmpty() && s.store!=null) s.store.put(key,out.toString());
    }
}
