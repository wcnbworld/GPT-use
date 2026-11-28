package com.requiem.pet;

/** Read-only explanation of the same gates used by scheduling. */
public final class ProactiveStatus {
    public static final class Input {
        boolean enabled, configured, running, unlocked, quiet, focused, sleeping, busy, chatOpen,timed;
        boolean watching, frameReady, unreadable, changed, casual, waitingReply, hasTopic,news;
        int hour;
        long now, screenAt, casualAt,newsAt;
    }
    public final String state, message;
    public final long nextAt;
    private ProactiveStatus(String state, String message, long nextAt) { this.state = state; this.message = message; this.nextAt = nextAt; }
    private static ProactiveStatus pause(String state, String message) { return new ProactiveStatus(state, message, 0); }
    public static ProactiveStatus evaluate(Input in) {
        if (!in.enabled) return pause("disabled", "主动聊天未开启");
        if (!in.configured) return pause("key", "请先保存 API Key");
        if (!in.running) return pause("service", "开启悬浮桌宠或画面共享后开始等待");
        if (!in.unlocked) return pause("locked", "锁屏中，暂停主动聊天");
        if (in.hour < 8 || in.hour >= 23) return pause("night", "夜间暂停 · 08:00 后再检查");
        if (in.quiet) return pause("quiet", "安静陪伴中，暂停主动聊天");
        if (in.focused) return pause("focus", "专注中，暂停主动聊天");
        if (in.sleeping) return pause("sleep", "桌宠休息中，暂停主动聊天");
        if (in.busy) return pause("busy", "正在处理对话，完成后再检查");
        if (in.chatOpen) return pause("chat", "悬浮聊天已打开，暂停主动发言");
        if(in.timed)return waiting(in,in.screenAt,"等待下一次定时问候，工作中也可触发");
        if(in.news&&in.newsAt<=in.now)return waiting(in,in.screenAt,"等待一条真实新闻简讯");
        if (in.watching && !in.frameReady && !in.casual && !in.news) return pause("frame", "等待共享画面就绪");
        if (in.watching && in.frameReady && !in.unreadable && in.changed) return waiting(in, in.screenAt, "有新的画面，等待点评");
        if (in.watching && in.unreadable && !in.casual && !in.news) return pause("blank", "共享画面近乎黑屏，请重新共享或开启文字闲聊");
        if(in.news&&(!in.casual||in.waitingReply||!in.hasTopic))return waiting(in,Math.max(in.screenAt,in.newsAt),"等待下一次新闻简讯");
        if (!in.casual) return pause("unchanged", in.watching ? "画面未变，等待新内容" : "自然闲聊已关闭，等待共享新画面");
        if (in.waitingReply) return pause("reply", "两次闲聊未回应，聊天或摸摸我后恢复");
        if (!in.hasTopic) return pause("topic", "近期话题已聊过，等新话题再说");
        return waiting(in, Math.max(in.screenAt, in.casualAt), in.watching ? (!in.frameReady || in.unreadable ? "共享画面暂不可读，等待文字闲聊" : "画面未变，接下来可自然闲聊") : "等待下一次自然闲聊");
    }
    private static ProactiveStatus waiting(Input in, long at, String message) {
        return at > in.now ? new ProactiveStatus("waiting", message, at) : pause("ready", "已到最早时间，等待检查是否有合适内容");
    }
}
