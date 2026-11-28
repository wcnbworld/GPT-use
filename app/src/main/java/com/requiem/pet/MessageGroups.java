package com.requiem.pet;
import org.json.*;
/** Categorizes existing records without losing their timestamps or conversation context. */
final class MessageGroups {
 static JSONArray migrate(JSONArray input){JSONArray out=new JSONArray();String inherited="chat";
  for(int i=0;i<input.length();i++){JSONObject item=input.optJSONObject(i);if(item==null)continue;
   String role=item.optString("role"),content=item.optString("content"),category=item.optString("category");
   if(!category.equals("chat")&&!category.equals("proactive")){if(role.equals("user"))inherited=content.startsWith("[主动陪伴] ")?"proactive":"chat";category=inherited;}else inherited=category;
   try{JSONObject copy=new JSONObject(item.toString());copy.put("category",category);out.put(copy);}catch(JSONException ignored){}
  }return out;
 }
 static JSONArray display(JSONArray input,String category){JSONArray out=new JSONArray();for(int i=0;i<input.length();i++){JSONObject item=input.optJSONObject(i);if(item!=null&&category.equals(item.optString("category")))out.put(item);}JSONArray visible=NewsFeed.displayHistory(out);if(!category.equals("proactive"))return visible;JSONArray replies=new JSONArray();for(int i=0;i<visible.length();i++){JSONObject item=visible.optJSONObject(i);if(item!=null&&!"user".equals(item.optString("role")))replies.put(item);}return replies;}
 static JSONArray remove(JSONArray input,String category){JSONArray out=new JSONArray();for(int i=0;i<input.length();i++){JSONObject item=input.optJSONObject(i);if(item!=null&&!category.equals(item.optString("category")))out.put(item);}return out;}
 static JSONArray trim(JSONArray input){int chat=0,proactive=0;java.util.ArrayList<JSONObject> kept=new java.util.ArrayList<>();for(int i=input.length()-1;i>=0;i--){JSONObject item=input.optJSONObject(i);if(item==null)continue;boolean auto="proactive".equals(item.optString("category"));if(auto?++proactive<=40:++chat<=40)kept.add(item);}JSONArray out=new JSONArray();for(int i=kept.size()-1;i>=0;i--)out.put(kept.get(i));return out;}
 static JSONArray modelContext(JSONArray history){
  int limit=24,reserve=4;
  java.util.Set<Integer> selected=new java.util.HashSet<>();
  int chat=0,proactive=0;
  for(int i=history.length()-1;i>=0&&selected.size()<limit;i--){
   JSONObject row=history.optJSONObject(i);
   if(row==null||!ChatHistoryQuery.included(row))continue;
   boolean automatic="proactive".equals(row.optString("category"));
   if(automatic ? chat>=reserve || proactive<limit-reserve : proactive>=reserve || chat<limit-reserve){
    selected.add(i);
    if(automatic)proactive++;else chat++;
   }
  }
  for(int i=history.length()-1;i>=0&&selected.size()<limit;i--){
   JSONObject row=history.optJSONObject(i);
   if(row!=null&&ChatHistoryQuery.included(row))selected.add(i);
  }
  JSONArray rows=new JSONArray();
  for(int i=0;i<history.length();i++)if(selected.contains(i))rows.put(history.opt(i));
  return rows;
 }
}
