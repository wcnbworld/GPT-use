package com.requiem.pet;

import java.util.List;
import java.util.Locale;

/** Recent-task evidence only; never choose a card by its position or tap a clear-all control. */
final class RecentTaskPolicy {
    static boolean host(String pkg){return pkg!=null&&(pkg.equals("com.miui.home")||pkg.equals("com.android.launcher3")||pkg.equals("com.google.android.apps.nexuslauncher")||pkg.equals("com.android.systemui"));}
    static boolean label(String text,String wanted){
        if(text==null||wanted==null||wanted.isEmpty())return false;
        String clean=text.trim();
        return clean.equals(wanted)||clean.matches(java.util.regex.Pattern.quote(wanted)+"[,，\\n]\\s*(已锁定|未锁定|锁定|解锁|Locked|Unlocked)");
    }
    static boolean cardId(String id){
        String name=id==null?"":id.substring(id.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
        return name.matches("(task|task_view|taskview|task_card|task_container|recent_task|recent_task_view|recents_task_view)");
    }
    static boolean locked(String text){return text!=null&&(text.contains("已锁定")||text.contains("取消锁定")||text.trim().equalsIgnoreCase("unlock")||text.toLowerCase(Locale.ROOT).contains("locked")&&!text.toLowerCase(Locale.ROOT).contains("unlocked")||text.trim().equals("锁定"));}
    static boolean dismissal(String text){return text!=null&&text.trim().matches("关闭|移除|关闭任务|移除任务|关闭应用|Dismiss|Close|Remove|Dismiss task|Close app");}
    static final class Box {
        final int left,top,right,bottom;
        Box(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;}
        int width(){return right-left;}int height(){return bottom-top;}float x(){return(left+right)/2f;}float y(){return(top+bottom)/2f;}
        boolean usable(int w,int h){return w>0&&h>0&&left>=0&&top>=0&&right<=w&&bottom<=h&&width()>w*.18&&height()>h*.15&&(long)width()*height()<(long)w*h*.85;}
    }
    // Only MIUI's observed arrangement can authorize gesture fallback; other launchers need ACTION_DISMISS.
    static float[] gesture(String host,Box target,List<Box> cards,int w,int h){
        if(!"com.miui.home".equals(host)||!target.usable(w,h)||cards.size()<2)throw new IllegalArgumentException("无法确定任务卡片的移除方式，请手动处理");
        boolean vertical=false,horizontal=false;
        for(Box other:cards){if(!other.usable(w,h))continue;if(Math.abs(other.y()-target.y())>target.height()*.45)vertical=true;if(Math.abs(other.x()-target.x())>target.width()*.45)horizontal=true;}
        float x=target.x(),y=target.y();
        if(vertical){float end=x<w/2f?2:w-2;return new float[]{x,y,end,y};}
        if(horizontal)return new float[]{x,y,x,2};
        throw new IllegalArgumentException("无法确定任务布局，未执行移除，请手动处理");
    }
}
