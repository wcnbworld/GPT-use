package com.requiem.pet;

/** Keeps staged decoding from looping or skipping the authored touch movement. */
final class ActionPlayback {
    static boolean requiresComplete(String trigger){return ActionRules.REPLY.equals(trigger)||"hold".equals(trigger)||"walk_left".equals(trigger)||"walk_right".equals(trigger)||trigger!=null&&trigger.matches("click[1-8]");}
    static long deadline(String id,String trigger,long now,long duration){
        return "sleep".equals(id)&&("sleep".equals(trigger)||"manual".equals(trigger))?0:now+duration;
    }
    static boolean closesTap(long bubbleSequence,long currentSequence,String trigger){
        return bubbleSequence>=0&&bubbleSequence==currentSequence&&"click1".equals(trigger);
    }
    static boolean headPat(String id,String name){
        return name!=null&&name.contains("说话")?false:"touch".equals(id)||name!=null&&name.contains("摸头");
    }
    static long actionDuration(String id,String name,long configured,int fps,int frames){
        return headPat(id,name)&&frames>1?(frames*1000L+fps-1)/fps:duration(configured,fps,frames);
    }
    static boolean closesTapImmediately(long bubbleSequence,long currentSequence,String trigger,String id,String name){
        return closesTap(bubbleSequence,currentSequence,trigger)&&!headPat(id,name);
    }
    static long duration(long configured,int fps,int frames){return Math.max(configured,(frames*1000L+fps-1)/fps);}
    static int index(long now,long start,int fps,int available,boolean loading,boolean reduced){
        if(available<=1||reduced)return 0;
        long frame=Math.max(0,now-start)*fps/1000;
        return loading?(int)Math.min(available-1,frame):(int)(frame%available);
    }
    static long resumeStart(long now,long start,int fps,int available){
        if(available<=0)return start;
        double shown=Math.min(Math.max(0,now-start),(available-1)*1000.0/fps);
        return now-(long)Math.ceil(shown);
    }
    static boolean needsFullProbe(boolean initial,int visible,int authored){return initial&&visible==0&&authored>8;}
}
