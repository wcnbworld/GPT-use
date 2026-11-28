package com.requiem.pet;
/** Reject likely credential/image text rather than silently rewriting private conversations. */
final class CloudPrivacy {
    static void check(String payload){
        if(payload.contains("data:image/"))throw new IllegalArgumentException("备份文本含内嵌图片，未上传；第一版仅备份文字数据");
        if(java.util.regex.Pattern.compile("(?:tvly-[A-Za-z0-9_-]{8,}|sk-[A-Za-z0-9_-]{12,}|ya29\\.[A-Za-z0-9._-]{12,}|eyJ[A-Za-z0-9_-]{12,}\\.[A-Za-z0-9_-]{12,}\\.[A-Za-z0-9_-]{12,})").matcher(payload).find())
            throw new IllegalArgumentException("备份文本疑似包含API密钥或Google令牌，未上传；请先清理文字中的凭证");
    }
}
