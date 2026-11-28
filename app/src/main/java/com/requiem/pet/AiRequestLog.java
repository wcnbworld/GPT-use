package com.requiem.pet;
import org.json.*;
/** Bounded metadata-only trace; never store prompts, screenshots, endpoints or credentials. */
final class AiRequestLog {
    private JSONArray items=new JSONArray();private long next;
    AiRequestLog(String saved){try{JSONArray source=new JSONArray(saved);for(int i=Math.max(0,source.length()-20);i<source.length();i++){
        JSONObject item=source.getJSONObject(i);
        JSONObject clean=new JSONObject().put("id",++next).put("source",item.optString("source")).put("profile",item.optString("profile")).put("model",item.optString("model")).put("at",item.optLong("at")).put("elapsedMs",item.optLong("elapsedMs")).put("status",item.optString("status").equals("请求中")?"上次运行未完成":item.optString("status"));items.put(clean);
    }}catch(Exception invalid){items=new JSONArray();}}
    synchronized long begin(String source,String profile,String model,long at)throws Exception{
        JSONObject item=new JSONObject().put("id",++next).put("source",source).put("profile",profile).put("model",model).put("at",at).put("elapsedMs",0).put("status","请求中");items.put(item);
        if(items.length()>20){JSONArray kept=new JSONArray();for(int i=items.length()-20;i<items.length();i++)kept.put(items.opt(i));items=kept;}return next;
    }
    synchronized void finish(long id,long elapsed,boolean success){for(int i=0;i<items.length();i++){JSONObject item=items.optJSONObject(i);if(item!=null&&item.optLong("id")==id)try{item.put("elapsedMs",Math.max(0,elapsed)).put("status",success?"已返回":"失败或取消");}catch(Exception ignored){}}}
    synchronized JSONArray snapshot(){try{return new JSONArray(items.toString());}catch(Exception ignored){return new JSONArray();}}
    synchronized String serialize(){return items.toString();}
}
