package com.requiem.pet;

import java.util.*;
import java.util.regex.*;

/** Intent boundary shared by typed, spoken and previewed phone commands. */
final class PhoneIntent {
    static boolean nonAction(String raw){
        if(raw==null)return true;String q=raw.trim();
        return q.matches("(?s).*([?？]|怎么|如何|为什么|是什么|有什么|能不能|是否|会不会|要不要|可不可以|好不好|有没有|比如|例如|举例|例子|假设|如果|假如|不要|不许|不能|不用|不想|不需要|不必|不烦|不吵|没那么|暂时不|先不|别再|别帮|别打开|别关闭|别设置|别启动|别点击|别移除|别退出|会怎样|会怎么样|是什么意思|安全吗).*" )
            ||q.matches("(?s).*(吗|么|呢)[。！!]*$")||q.matches("(?s)^[“\"「《].*");
    }
    private static boolean forbidOffer(String q){return q.matches("(?s).*(如果|假如|假设|比如|例如|举例|例子|不要|不许|不能|不用|不想|不需要|不必|不烦|不吵|没那么|暂时不|先不|别再|昨天|之前|以前|上次|刚才|已经|笔记|记录|搜索|检索|查找|总结|分析|为什么|原理|有什么用|[“”\"「」《》]).*");}
    static final class Action {final String label,command;Action(String l,String c){label=l;command=c;}}
    static final class Proposal {final String reply;final List<Action> actions;Proposal(String r,List<Action>a){reply=r;actions=a;}}
    private static Proposal make(String reply,Action...actions){
        for(Action action:actions)try{if(!PhoneCommand.parse(action.command).kind.equals("settings"))return null;}catch(IllegalArgumentException invalid){return null;}
        return new Proposal(reply,Arrays.asList(actions));
    }
    private static String app(String value){String a=value.trim().replaceFirst("^(我觉得|我感觉|感觉|最近|总觉得|我的|我用的)","").replaceFirst("的$","").trim();return a.matches("[\\p{L}\\p{N} ._'·-]{1,32}")?a:"";}
    static Proposal suggest(String raw){
        if(raw==null||raw.length()>120||forbidOffer(raw))return null;String q=raw.trim();
        if(q.equals("静音"))return make("要调整手机声音吗？可以先打开设置查看，我还没有静音。",new Action("查看声音设置","打开声音设置"));
        if(!q.matches("(?s).*(烦|吵|太多|太频繁|一直响|老是响|打扰|怎么|如何|在哪|哪里|太大|太小|太亮|太暗|刺眼|想调整|想设置|想改).*"))return null;
        if(q.matches("^(通知|推送|消息提醒).*(烦|太多|太频繁|一直响|打扰|怎么|如何|在哪|哪里).*"))return make("可以到系统通知设置里调整，我还没有修改设置。",new Action("调整通知","打开通知设置"));
        Matcher notifications=Pattern.compile("^(.{1,40}?)(?:的)?(?:通知|推送|消息提醒).*$").matcher(q);
        if(notifications.matches()){
            String target=app(notifications.group(1));if(target.isEmpty())return null;
            boolean system=target.matches("手机|系统|这些|全部");String command=system?"打开通知设置":"打开"+target+"的通知设置";
            return make("通知太多确实打扰。可以点下面调整，我还没有替你改设置。",new Action(system?"调整通知":"调整"+target+"通知",command));
        }
        Matcher noisy=Pattern.compile("^(.{1,32}?)(?:实在|真的|也)?太吵(?:了)?[。！!]*$").matcher(q);
        if(noisy.matches()){
            String target=app(noisy.group(1));if(!target.isEmpty()&&!target.matches("手机|系统|声音|音量"))return make("是通知打扰，还是播放声音太大？选一个入口再调整。",new Action("调整通知","打开"+target+"的通知设置"),new Action("调整声音","打开声音设置"));
        }
        if(q.matches("(?s).*(亮度|屏幕|显示).*(太亮|太暗|刺眼|怎么调|如何调|在哪调|哪里调).*"))return make("可以到显示设置里调整亮度，我还没有修改数值。",new Action("调整显示","打开亮度设置"));
        if(q.matches("(?s).*(声音|音量|铃声|手机).*(太吵|太大|太小|怎么静音|如何静音|怎么调|如何调).*"))return make("可以到声音设置里调整，我还没有改变音量或静音状态。",new Action("调整声音","打开声音设置"));
        return null;
    }
}
