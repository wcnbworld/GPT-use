package com.requiem.pet;
import org.json.*;
/** Widgets read only the proactive category, never the latest manual chat reply. */
final class WidgetMessage {
 static String latest(String raw){
  try{JSONArray items=MessageGroups.display(MessageGroups.migrate(new JSONArray(raw)),"proactive");
   for(int i=items.length()-1;i>=0;i--){JSONObject item=items.optJSONObject(i);if(item==null||!"assistant".equals(item.optString("role")))continue;String text=item.optString("content").trim();if(!text.isEmpty()&&!"[SILENT]".equals(text))return text;}
   return "等待下一条主动消息";
  }catch(JSONException invalid){return "暂时无法读取主动消息";}
 }
}
