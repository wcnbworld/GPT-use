package com.requiem.pet;

/** Local playback evidence. A player callback cannot verify what the listener heard. */
final class SpeechPlaybackState {
    enum Phase { NONE, PREPARING, PLAYING, FINISHED, STOPPED, FAILED, MUTED }
    private long attempt;
    private Phase phase=Phase.NONE;
    private boolean started;
    private String engine="";

    synchronized long begin(String engine){
        this.engine=engine;
        phase=Phase.PREPARING;
        started=false;
        return ++attempt;
    }

    synchronized void update(long token,Phase next){
        if(token==0||token!=attempt||phase!=Phase.PREPARING&&phase!=Phase.PLAYING)return;
        if(next==Phase.PLAYING)started=true;
        phase=next;
    }

    synchronized String describe(){
        switch(phase){
            case PREPARING:return "最近一条"+engine+"朗读正在准备，还没有开始播放。";
            case PLAYING:return "播放器已开始播放最近一条"+engine+"朗读。";
            case FINISHED:return "播放器显示最近一条"+engine+"朗读已播完。";
            case STOPPED:return "最近一条"+engine+"朗读"+(started?"开始播放后已停止。":"在开始前已停止。");
            case FAILED:return "最近一条"+engine+"朗读"+(started?"开始播放后出错。":"未能开始播放。");
            case MUTED:return "媒体音量为零或已静音，最近一条朗读已跳过。";
            default:return "本次运行还没有桌宠朗读记录。";
        }
    }

    static boolean testRequest(String prompt){
        return normalized(prompt).matches("(?:请|帮我)?(?:测试|试试|试听)(?:一下)?(?:豆包)?(?:朗读|语音播报|语音)(?:一下)?");
    }

    static boolean playbackQuestion(String prompt){
        String question=normalized(prompt);
        if(!question.matches(".*(?:刚才|刚刚|上一条|上条|有没有|有没|是不是|是否|吗|没|了).*"))return false;
        return question.matches("(?:你|桌宠|豆包|助手)?(?:刚才|刚刚|刚才那条|上一条|上条|之前|现在|目前)?(?:你|桌宠|豆包|助手)?(?:到底)?(?:有没有|有没|有|是不是|是否)?(?:出声|发声|声音|朗读|播报|语音播报)(?:了没|了吗|了没有|过吗|没|没有|了|吗|成功了吗|成功吗)?");
    }

    static boolean mediaQuestion(String prompt){
        String question=normalized(prompt);
        if(!question.matches(".*(?:检测|看看|检查|有没有|有没|是否|是不是|吗|没).*")
            && (prompt==null||!prompt.trim().matches(".*[?？]")))return false;
        return question.matches("(?:请|帮我)?(?:检测|看看|检查)?(?:手机|系统)?(?:现在|目前|当前)?(?:手机|系统)?(?:有|有没有|有没|是否|是不是|正在|在)?(?:在)?(?:播放媒体|媒体播放|播放音乐|放音乐|媒体在播放|别的声音|其他声音|外界声音|环境声音)(?:吗|没|没有|了没)?");
    }

    private static String normalized(String prompt){
        return prompt==null?"":prompt.replaceAll("[\\s，。！？、,.!?]+","");
    }
}
