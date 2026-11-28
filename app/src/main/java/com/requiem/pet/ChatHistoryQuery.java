package com.requiem.pet;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.ZoneId;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ChatHistoryQuery {
    static final String REQUEST = "[本机聊天回查] ";
    static final String RESULT = "【聊天记录回查】";
    static final int LIMIT = 8;
    private static final Pattern COMMAND = Pattern.compile(
        "^(?:(?:请|能不能|帮我|给我|麻烦)[，,\\s]*)*(?:查看|查找|查一下|查查|查|读取|读一下|看看|回顾|回查|搜索|翻一下|翻翻)"
        + "(?:\\s|我的?)?(?:和你|你自己的|自己的|我们的|你的)?(?:最近的?|以前的?|历史的?)?(普通和主动|主动和普通|普通|主动)?"
        + "(?:聊天|对话|消息)(?:记录|历史)?(?:里的?|中的?|中)?(.*)$");

    final String category;
    final String keyword;

    private ChatHistoryQuery(String category,String keyword) {
        this.category=category;
        this.keyword=keyword;
    }

    static ChatHistoryQuery parse(String prompt) {
        if(prompt==null)return null;
        Matcher match=COMMAND.matcher(prompt.trim());
        if(!match.matches())return null;
        String kind=match.group(1);
        String keyword=match.group(2).trim().replaceFirst("^[：:,，\\s]+","")
            .replaceFirst("^(?:提到过的?|提到的?|说过的?|关于)","")
            .replaceAll("^[“「\\\"]+|[”」\\\"。！？?！]+$","").trim();
        if(keyword.length()>120)return null;
        return new ChatHistoryQuery("普通".equals(kind)?"chat":"主动".equals(kind)?"proactive":"",keyword);
    }

    static boolean included(JSONObject row) {
        String content=row.optString("content");
        return !content.startsWith(REQUEST)&&!content.startsWith(RESULT)
            &&!("proactive".equals(row.optString("category"))&&"user".equals(row.optString("role")));
    }

    JSONArray recentFallback(JSONArray history) {
        JSONArray results=new JSONArray();
        for(int i=history.length()-1;i>=0&&results.length()<LIMIT;i--){
            JSONObject row=history.optJSONObject(i);
            if(row!=null&&included(row)&&(category.isEmpty()||category.equals(row.optString("category")))
                &&row.optString("content").contains(keyword))results.put(row);
        }
        return results;
    }

    String format(JSONArray rows,ZoneId zone,boolean completeArchive) {
        if(rows.length()==0)return RESULT+" "+(completeArchive?"本机聊天档案":"本机近期聊天记录")+"里没有找到"+(keyword.isEmpty()?"对应记录。":"“"+keyword+"”。");
        StringBuilder out=new StringBuilder(RESULT).append(completeArchive?" 最近匹配的记录":" 近期记录");
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            String text=row.optString("content");
            int hit=keyword.isEmpty()?0:text.indexOf(keyword);
            int start=Math.max(0,hit-30);
            if(start>0&&Character.isLowSurrogate(text.charAt(start)))start--;
            String excerpt=LifeMemory.cut(text.substring(start).replaceAll("\\s+"," "),170);
            out.append("\n").append(ChatTimestamp.format(row.optLong("time"),zone)).append(" · ")
                .append("proactive".equals(row.optString("category"))?"主动":"普通").append(" · ")
                .append("user".equals(row.optString("role"))?"你":"桌宠").append("\n")
                .append(start>0?"…":"").append(excerpt);
        }
        return out.toString();
    }
}
