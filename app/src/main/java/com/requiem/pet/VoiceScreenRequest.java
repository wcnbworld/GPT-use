package com.requiem.pet;

import java.util.regex.Pattern;

/** Explicit current-screen speech requests; ordinary speech never silently becomes an image upload. */
final class VoiceScreenRequest {
    private static final String SUBJECT="(?:桌面|屏幕|画面|页面|界面|截图)";
    private static final Pattern ASK=Pattern.compile("(?:看看|看一下|看下|看一看|看一眼|瞧瞧|瞧一下|看|查看|分析|评价|识别|读取|读一下|描述|说说).{0,16}"+SUBJECT+"|"+SUBJECT+".{0,12}(?:有什么|是什么|什么内容|什么东西|显示了什么|看到了什么|看得到吗|看得见吗)");
    private static final Pattern DENY=Pattern.compile("(?:不要|不用|别|无需|不必|不需要).{0,12}(?:截图|截屏|附图|附带|上传|发送画面|发送屏幕|看.{0,8}"+SUBJECT+")|(?:don't|donot).{0,16}(?:screen|screenshot)",Pattern.CASE_INSENSITIVE);
    private static final Pattern ENGLISH=Pattern.compile("(?:look at|see|check|analyse|analyze|describe).{0,16}(?:screen|desktop|current page)",Pattern.CASE_INSENSITIVE);
    static boolean attach(boolean together,String raw){
        if(!together||raw==null)return false;
        String q=raw.trim().replaceAll("[\\s，,。！？?!：:]","");
        if(q.isEmpty()||q.contains("看看外面")||DENY.matcher(q).find())return false;
        if(q.matches(".*(?:如果我说|假如我说|例如说|比如说|怎么设置|如何设置|怎么开启|如何开启|怎么配置|如何配置).*"))return false;
        if(LocalCommand.classify(raw)!=LocalCommand.Kind.CHAT)return false;
        return ASK.matcher(q).find()||q.matches("^(?:请|帮我|你|麻烦你|再|现在|先)*(?:看看|看一下|看下|看一眼)(?:这里|这个|这儿)$")||ENGLISH.matcher(raw).find();
    }
}
