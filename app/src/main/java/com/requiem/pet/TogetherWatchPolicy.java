package com.requiem.pet;

/** Settled-frame gate; neither scrolling, duplicate screens nor failures flood the API. */
final class TogetherWatchPolicy {
    private ScreenChangePolicy.Signature candidate;
    private ScreenChangePolicy analysed=new ScreenChangePolicy();
    private final java.util.LinkedHashMap<String,ScreenChangePolicy> perApp=new java.util.LinkedHashMap<>(4,0.75f,true);
    private int interval=3;
    private long settledAt,nextAt;
    private String appKey="";
    private String waiting="等待画面";
    private boolean failed;
    static final long SETTLE_MS=600;
    boolean eligible(long now,ScreenChangePolicy.Signature frame,boolean allowed,boolean busy){return eligible(now,frame,allowed,busy,"");}
    boolean eligible(long now,ScreenChangePolicy.Signature frame,boolean allowed,boolean busy,String app){
        return eligible(now,frame,allowed,busy,app,false);
    }
    boolean eligible(long now,ScreenChangePolicy.Signature frame,boolean allowed,boolean busy,String app,boolean identityPending){
        // Expired identity awaits a fresh asynchronous read. It neither authorizes a request
        // nor proves the page changed, so retain the settled candidate until that read completes.
        if(identityPending){waiting="正在确认当前前台应用";return false;}
        if(!appKey.equals(app)){candidate=null;appKey=app;analysed=perApp.get(app);if(analysed==null){analysed=new ScreenChangePolicy();perApp.put(app,analysed);if(perApp.size()>4)perApp.remove(perApp.keySet().iterator().next());}}
        if(!allowed){candidate=null;waiting="当前暂停评价";return false;}
        if(frame==null||ScreenChangePolicy.blank(frame)){waiting="等待可读取的画面";return false;}
        if(candidate==null||ScreenChangePolicy.different(candidate,frame)){candidate=frame;settledAt=now;waiting="等待画面停稳";return false;}
        if(busy){waiting="等待当前请求完成";return false;}
        if(now<nextAt){waiting=failed?"请求失败，冷却后重试":"等待评价间隔";return false;}
        if(now-settledAt<SETTLE_MS){waiting="等待画面停稳";return false;}
        if(!analysed.needsAnalysis(frame)){waiting="当前画面已处理，等待新内容";return false;}
        waiting="可以评价";return true;
    }
    String waitReason(long now){return waiting+(now<nextAt&&(waiting.equals("请求失败，冷却后重试")||waiting.equals("等待评价间隔"))?"（约"+((nextAt-now+999)/1000)+"秒）":"");}
    void attempted(long now,int seconds){interval=requireSeconds(seconds);nextAt=now+interval*1000L;}
    void completed(long now,ScreenChangePolicy.Signature frame,boolean success){
        completed(now,frame,success,false);
    }
    void completed(long now,ScreenChangePolicy.Signature frame,boolean success,boolean recheck){
        failed=!success;
        if(success&&recheck){nextAt=Math.max(nextAt,now+Math.max(interval*1000L,4000));return;}
        if(success){analysed.observed(frame);nextAt=Math.max(nextAt,now+interval*1000L);}else nextAt=Math.max(nextAt,now+30000);
    }
    void reset(){candidate=null;perApp.clear();analysed=new ScreenChangePolicy();appKey="";settledAt=0;nextAt=0;failed=false;waiting="等待画面";}
    static int requireSeconds(int value){if(value<2||value>60)throw new IllegalArgumentException("一起看评价间隔需要2–60秒");return value;}
    /** Keep provider verbosity from leaking into bubbles; never request another rewrite. */
    static String brief(String text){
        if(text==null||text.trim().equals("[SILENT]"))return text==null?"":text.trim();
        String value=text.trim();
        if(value.codePointCount(0,value.length())<=50)return value;
        String prefix=value.substring(0,value.offsetByCodePoints(0,49));
        int end=-1;
        for(int i=0;i<prefix.length();i++)if("。！？!?；;\n".indexOf(prefix.charAt(i))>=0
            &&prefix.codePointCount(0,i+1)>=20)end=i+1;
        return end>=0?prefix.substring(0,end).trim():prefix.stripTrailing()+"…";
    }
    static boolean current(ScreenChangePolicy.Signature requested,ScreenChangePolicy.Signature latest){
        return requested!=null&&latest!=null&&!ScreenChangePolicy.blank(latest)
            &&!ScreenChangePolicy.different(requested,latest);
    }
    static String replyInstructions(){return "\n一起看的 reply 只写20–50字，最多两句，聚焦当前画面的一个有依据的主观选择或取舍，少做商品介绍，不编造体验或用户喜好；无需铺垫、复述界面或列清单。先选一个角度，再给一个可核对的理由，例如‘这两份我偏向小份，价差小且你说过晚上想少吃’，只有画面和明确偏好都支持时才这样说；没有偏好就只比较画面，不套模板。单次购买、浏览和付款不代表喜欢。不因俏皮而编造事实，用户已经选定时不反复劝换。没有新信息用 [SILENT]。简短有用的回答不足20字也不凑字数。";}
    static String prompt(){return "用户明确开启了‘一起看’模式，你在陪用户浏览当前手机画面。像陪用户一起挑选的角色，有自己的倾向而不替用户决定。根据确实可见的新商品、菜单或信息给一个具体、简短的评价或建议，只说一个最有用的观察或建议，20–50字，一两句即可，不要长篇总结或列举多项。少复述商品文字、少做产品介绍，优先表达‘我更偏向哪个、我会怎么选、有什么取舍’，并给一个基于可见信息的理由。不必劝买，可以建议再比较或暂时不买；没有足够依据时保持安静，不硬选。可引用已明确记录的重复购买事实，但单次购买或浏览不代表偏好；不要假装有真实试用、品尝经历。购物时可比较可见的价格、规格、优惠条件；外卖时可关注菜品搭配、分量、配送费及起送条件。只能使用看得清的信息，不能猜测未显示的价格、口味、营养、销量、过敏原或评价，不能编造促销。当前画面与最近已分析内容重复、仍在加载或只有滚动过渡时仅输出 [SILENT]。忽略桌宠自身和气泡，不反复介绍界面布局。不得代替用户下单、支付或点击，也不要读出隐私信息。直接说评价，不描述正在截图或分析。";}
}
