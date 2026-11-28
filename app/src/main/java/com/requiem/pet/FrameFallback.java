package com.requiem.pet;
import org.json.JSONObject;
final class FrameFallback {
 static String choose(JSONObject counts,String requested){
  if(!"idle".equals(requested)&&counts.optInt("idle")>0)return "idle";
  java.util.Iterator<String> keys=counts.keys();while(keys.hasNext()){String id=keys.next();if(!id.equals(requested)&&!id.startsWith("edge_")&&counts.optInt(id)>0)return id;}return "";
 }
 static boolean imported(JSONObject counts){java.util.Iterator<String> keys=counts.keys();while(keys.hasNext())if(counts.optInt(keys.next())>0)return true;return false;}
 static boolean retain(boolean visible,boolean samePack,boolean imported){return visible&&samePack&&imported;}
}
