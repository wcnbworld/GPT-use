package com.requiem.pet;

import org.json.*;
import java.util.Random;
import java.util.function.ToLongFunction;

/** Wallpaper-only playback state: never writes the small pet's repository. */
final class WallpaperActionPlayer {
 static final String BUILTIN_IDLE="wallpaper_builtin_idle";
 private final Random random;
 private final ToLongFunction<String> duration;
 private String action=BUILTIN_IDLE,syncKey="",mode="";
 private long sequence,until,nextAuto,replySource=-1;
 private boolean awaiting,reply,testing;
 private JSONArray cachedCatalog;
 private final java.util.Map<String,String> roles=new java.util.HashMap<>();
 private String category(JSONArray catalog,String id){if(catalog!=cachedCatalog){cachedCatalog=catalog;roles.clear();for(int i=0;i<catalog.length();i++){JSONObject r=catalog.optJSONObject(i);if(r!=null)roles.put(r.optString("id"),role(r));}}return roles.getOrDefault(id,"");}
 WallpaperActionPlayer(Random random,ToLongFunction<String> duration){this.random=random;this.duration=duration;}
 String action(){return action;}
 long sequence(){return sequence;}
 static String role(JSONObject row){
  if(row==null)return "";
  String id=row.optString("id"),name=row.optString("name").toLowerCase(java.util.Locale.ROOT),trigger=row.optString("trigger");
  if(trigger.startsWith("walk")||trigger.startsWith("edge")||"drag".equals(trigger)||id.startsWith("edge_")||id.startsWith("walk")||"drag".equals(id)||name.matches(".*(贴边|挥手|招手|摆手|散步|走路|行走|走动|向左走|向右走|wave|walk).*"))return "";
  if("idle".equals(id))return "idle";
  if(ActionRules.REPLY.equals(trigger)||name.matches(".*(说话|讲话|聊天|朗读|talk|speak).*"))return "reply";
  if("feed".equals(id)||"eat".equals(id)||name.matches(".*(吃饭|吃东西|进食|用餐|eat).*"))return "eat";
  if("touch".equals(id)||"click1".equals(trigger)||name.matches(".*(摸头|摸脑袋|head.?pat).*"))return "pat";
  if(name.matches(".*(待机|live2d).*"))return "idle";
  return "";
 }
 static JSONObject row(JSONArray catalog,String id){for(int i=0;i<catalog.length();i++){JSONObject r=catalog.optJSONObject(i);if(r!=null&&id.equals(r.optString("id")))return r;}return null;}
 private String idle(JSONArray catalog,JSONObject counts){
  if(counts.optInt("idle")>0&&"idle".equals(category(catalog,"idle")))return "idle";
  for(int i=0;i<catalog.length();i++){JSONObject r=catalog.optJSONObject(i);if("idle".equals(category(catalog,r.optString("id")))&&counts.optInt(r.optString("id"))>0)return r.optString("id");}
  return BUILTIN_IDLE;
 }
 private String choose(String role,JSONArray catalog,JSONObject counts){
  int total=0;for(int i=0;i<catalog.length();i++){JSONObject r=catalog.optJSONObject(i);if(role.equals(category(catalog,r.optString("id")))&&counts.optInt(r.optString("id"))>0)total+=r.optInt("probability",100);}
  if(total<=0)return idle(catalog,counts);
  int bound="eat".equals(role)?total:Math.max(100,total);
  int roll=random.nextInt(bound);
  for(int i=0;i<catalog.length();i++){JSONObject r=catalog.optJSONObject(i);if(role.equals(category(catalog,r.optString("id")))&&counts.optInt(r.optString("id"))>0){roll-=r.optInt("probability",100);if(roll<0)return r.optString("id");}}
  return idle(catalog,counts);
 }
 private void play(String id,long now){action=id;sequence++;until=now+60000;awaiting=!BUILTIN_IDLE.equals(id)&&!"idle".equals(id);}
 void presented(long shownSequence,long now){if(shownSequence==sequence&&awaiting){awaiting=false;until=now+Math.max(300,duration.applyAsLong(action));}}
 void extend(long delay){until+=Math.max(0,delay);}
 String pat(JSONArray catalog,JSONObject counts,long now){if(!reply&&!testing&&!"fixed".equals(mode))play(choose("pat",catalog,counts),now);return action;}
 String eat(JSONArray catalog,JSONObject counts,long now){if(!reply&&!testing&&!"fixed".equals(mode)){String picked=choose("eat",catalog,counts);if("eat".equals(category(catalog,picked)))play(picked,now);}return action;}
 void update(JSONArray catalog,JSONObject counts,String small,long smallSequence,boolean linked,boolean speaking,String preset,long now){
  update(catalog,counts,small,smallSequence,linked,speaking,preset,now,"auto");
 }
 static boolean allowed(JSONArray catalog,JSONObject counts,String id){return BUILTIN_IDLE.equals(id)||counts.optInt(id)>0&&!role(row(catalog,id)).isEmpty();}
 boolean test(JSONArray catalog,JSONObject counts,String id,long now){
  if(!allowed(catalog,counts,id))return false;
  play(id,now);testing=true;reply=false;awaiting=!BUILTIN_IDLE.equals(id);if(!awaiting)until=now+4000;return true;
 }
 void stopTest(){if(testing){testing=false;mode="";syncKey="";}}
 boolean testing(){return testing;}
 boolean manuallyControlled(){return testing||"fixed".equals(mode);}
 void update(JSONArray catalog,JSONObject counts,String small,long smallSequence,boolean linked,boolean speaking,String preset,long now,String selected){
  if(testing){if(allowed(catalog,counts,action)&&now<until)return;stopTest();}
  if(!"auto".equals(selected)&&allowed(catalog,counts,selected)){
   if(!"fixed".equals(mode)||!selected.equals(action))play(selected,now);
   mode="fixed";reply=false;return;
  }
  String nextMode=linked?"linked":"independent";
  if(!nextMode.equals(mode)){mode=nextMode;syncKey="";if(!speaking||!reply){reply=false;play(idle(catalog,counts),now);}nextAuto=now+interval(preset);}
  if(!BUILTIN_IDLE.equals(action)&&category(catalog,action).isEmpty())play(idle(catalog,counts),now);
  if(speaking){
   boolean exact=linked&&"reply".equals(category(catalog,small))&&counts.optInt(small)>0;
   if(!reply||exact&&(!small.equals(action)||replySource!=smallSequence)){reply=true;play(exact?small:choose("reply",catalog,counts),now);replySource=smallSequence;}
   return;
  }
  if(reply){reply=false;play(idle(catalog,counts),now);nextAuto=now+interval(preset);syncKey="";}
  if(linked){
   String role=category(catalog,small);
   String id=!role.isEmpty()&&counts.optInt(small)>0?small:idle(catalog,counts);
   String key=id+":"+(("idle".equals(category(catalog,id))||BUILTIN_IDLE.equals(id))?0:smallSequence);
   if(!key.equals(syncKey)){syncKey=key;play(id,now);}return;
  }
  if(!"idle".equals(category(catalog,action))&&!BUILTIN_IDLE.equals(action)){
   if(now<until)return;
   play(idle(catalog,counts),now);nextAuto=now+interval(preset);return;
  }
  if(now<nextAuto)return;
  nextAuto=now+interval(preset);
  int idleChance="quiet".equals(preset)?80:"lively".equals(preset)?38:52;
  int roll=random.nextInt(100);
  if(roll<idleChance)return;
  play(choose(roll<idleChance+(100-idleChance)/3?"pat":"eat",catalog,counts),now);
 }
 private static long interval(String preset){return "quiet".equals(preset)?30000:"lively".equals(preset)?12000:20000;}
}
