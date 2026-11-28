package com.requiem.pet;
import org.json.*;
/** Delete by stable message ID, never by text, displayed position, or paired conversation turn. */
final class MessageDeletion {
    static JSONObject find(JSONArray messages,String id){
        if(id==null||id.isEmpty()||id.length()>128)throw new IllegalArgumentException("消息标识无效，未删除");
        JSONObject found=null;
        for(int i=0;i<messages.length();i++){JSONObject row=messages.optJSONObject(i);if(row!=null&&id.equals(row.optString("sync_id"))){if(found!=null)throw new IllegalArgumentException("消息标识冲突，未删除");found=row;}}
        return found;
    }
    static JSONObject target(JSONArray messages,String id){
        JSONObject found=find(messages,id);
        if(found==null)throw new IllegalArgumentException("这条消息已不存在，请刷新后再试");
        return found;
    }
    static JSONArray remove(JSONArray messages,String id){target(messages,id);JSONArray next=new JSONArray();for(int i=0;i<messages.length();i++){JSONObject row=messages.optJSONObject(i);if(row==null||!id.equals(row.optString("sync_id")))next.put(messages.opt(i));}return next;}
    static JSONArray removeTopics(JSONArray topics,String id){JSONArray next=new JSONArray();for(int i=0;i<topics.length();i++){JSONObject row=topics.optJSONObject(i);if(row==null||!id.equals(row.optString("message_id")))next.put(topics.opt(i));}return next;}
    static boolean lastAssistant(JSONArray messages,String id){for(int i=messages.length()-1;i>=0;i--){JSONObject row=messages.optJSONObject(i);if(row!=null&&"assistant".equals(row.optString("role")))return id.equals(row.optString("sync_id"));}return false;}
}
