package com.requiem.pet;
import java.util.*;

/** Pure local filtering and credential redaction before anything can reach a model. */
final class NotificationPolicy {
    private final LinkedHashMap<String,Long> recent=new LinkedHashMap<>();
    static boolean systemSource(String pkg){return Arrays.asList("android","com.android.systemui","com.android.settings","com.android.providers.downloads","com.android.providers.downloads.ui","com.android.packageinstaller","com.google.android.packageinstaller","com.miui.powerkeeper").contains(pkg);}
    static boolean allowed(String pkg,String own,boolean enabled,boolean system,Set<String> selected,boolean ongoing,boolean summary,boolean secret){
        return enabled&&!pkg.equals(own)&&!ongoing&&!summary&&!secret&&(selected.contains(pkg)||system&&systemSource(pkg));
    }
    static String cap(String value,int limit){if(value==null)return "";String v=value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]","").trim();return v.codePointCount(0,v.length())>limit?v.substring(0,v.offsetByCodePoints(0,limit)):v;}
    static boolean sensitive(String title,String body){return (title+" "+body).matches("(?is).*(验证码|校验码|动态码|安全码|口令|一次性密码|密码|密钥|(?:verification|security|login|authentication)\\s*code|one.?time|\\botp\\b|password|api[ _-]?key|secret[ _-]?key).*");}
    static String safeBody(String title,String body){return sensitive(title,body)?"收到含验证码或其他凭据的通知，请到原应用查看。":cap(body,2000);}
    static String safeTitle(String title,String body){return sensitive(title,body)?"敏感信息提醒":cap(title,120);}
    static boolean simpleSystem(String pkg,String title,String body){
        return systemSource(pkg)&&(title+" "+body).matches("(?is).*(电量不足|低电量|电池电量低|下载完成|下载已完成|已完成下载|安装完成|安装成功|low battery|download complete).*");
    }
    synchronized boolean fresh(String key,String title,String body,long now){
        String signature=key+"\u0000"+title+"\u0000"+body;
        recent.entrySet().removeIf(e->now-e.getValue()>300000);
        if(recent.containsKey(signature))return false;
        recent.put(signature,now);while(recent.size()>100)recent.remove(recent.keySet().iterator().next());return true;
    }
    synchronized void clear(){recent.clear();}
}
