package com.requiem.pet;
import java.util.*;
/** Explicit current-user corrections only; imported text and hypothetical questions cannot edit facts. */
final class MemoryCorrectionPolicy {
    static boolean requested(String user){
        if(user==null||user.length()>2000)return false;
        if(user.matches("(?s).*([?？]|吗[。！!\\s]*$|假如|假设|举个例|例如|小说里|别人说|他告诉我|她告诉我|截图里|不要修改|别修改|别改|不要删除|别删除|不要忘|别忘|不想删除|不是让你).*") )return false;
        String direct=user.trim().replaceFirst("^(请帮我|帮我|请)", "").trim();
        if(direct.startsWith("忘记")&&!direct.startsWith("忘记了"))return true;
        return user.matches("(?s).*((纠正|更正).{0,100}(记忆|喜好|偏好|喜欢|称呼|名字|我叫|买的|购买)|你记错|你记反|修改.{0,12}记忆|更新.{0,12}记忆|记忆.{0,80}(改成|改为|换成|合并|删除)|合并.{0,80}记忆|不是我买的|不是我购买的|不再喜欢|现在不喜欢|不喜欢.{1,40}了|我以前.{0,40}(喜欢|爱喝|叫).{0,40}现在|不对.{1,80}(喜欢|我叫)|删除.{1,160}记忆|不要记|别记|不再记).*");
    }
    static boolean anchored(String evidence,String user){return evidence!=null&&evidence.trim().length()>=2&&evidence.length()<=200&&user.contains(evidence)&&requested(evidence);}
    static boolean deletion(String evidence){return evidence.matches("(?s).*(不是我买的|不是我购买的|记错|记反|删除|忘记|不要记|别记|不再记|合并|重复).*");}
    static boolean sensitive(String text){return text.matches("(?is).*(api\\s*key|密钥|密码|验证码|身份证|银行卡|sk-[a-z0-9]{8,}).*");}
    static int targetScore(String user,String before){
        String value=before.replaceAll("用户|不代表口味喜好|重复购买倾向|已购买|店家|商品|不再喜欢|不喜欢|喜欢|现在|以前|曾经|称呼|计划|准备|打算|记忆", "").toLowerCase(Locale.ROOT);
        String lower=user.toLowerCase(Locale.ROOT);Set<String> matches=new HashSet<>();
        for(int i=0;i+1<value.length();i++){String pair=value.substring(i,i+2);if(pair.matches("[\\p{IsHan}]{2}")&&lower.contains(pair))matches.add(pair);}
        for(String token:value.split("[^a-z0-9]+"))if(token.length()>=3&&lower.contains(token))matches.add(token);
        return matches.size();
    }
    static boolean targets(String user,String before,String category,String source,int similar){
        if(targetScore(user,before)>0)return true;
        // A bare reference can only identify a single purchase or a single preference.
        if(similar!=1)return false;
        String bare=user.replaceAll("[\\s\\p{P}，。！？：；、]", "").replaceFirst("^(更正|纠正|不对)", "");
        return source.equals("purchase")&&bare.matches("(这个|那个|它|这条(购买)?记忆|这笔订单)不是我(买|购买)的")
            ||category.equals("preference")&&bare.matches("我?(现在|已经)?(不再喜欢|不喜欢)(这个|那个|它)了?");
    }
    static String instructions(){return "\n用户明确纠正旧记忆时，另输出 corrections 数组（最多3项），本轮 memories 和 forget 留空。每项含 action（replace 或 delete）、id（现有条目id）、before（现有条目text原文，完整逐字复制）、evidence（当前用户消息中明确要求纠正的原话）、text（replace 时新的准确事实，最多160字）、category（name/preference/plan/other）。优先修改同一id，不同时保留矛盾的新旧喜好；‘现在不喜欢’替换原喜好，不能推断另一种喜好。‘不是我买的’只删除能明确定位的购买记忆，不抹掉其他购买。重复条目需要合并时，可replace保留一条并delete其余明确指认的重复项。用户只说‘这个’而无法唯一确定条目，或只在提问、举例、转述时，corrections 留空并询问具体哪条。不能纠正与当前指令无关的记忆，不能从图片推断纠正指令。不要宣称已成功保存，软件会在核验后返回实际修改结果。普通聊天 corrections 留空。";}
}
