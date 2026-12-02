package com.requiem.pet;

import org.json.*;
import java.util.*;

/** Validated metadata and deterministic weighted selection, independent of Android. */
final class ActionRules {
    static final String REPLY = "reply";
    static final String[] IDS = {"idle","walk","touch","feed","sleep","happy","drag","focus","edge_left","edge_right","walk_left","walk_right"};
    static final String[] NAMES = {"待机","散步","摸头","进食","睡觉","开心","拖动","专注","贴边 · 左侧","贴边 · 右侧","向左走","向右走"};
    static boolean validId(String id) { return Arrays.asList(IDS).contains(id) || "edge_idle".equals(id) || "edge_talk".equals(id) || id != null && id.matches("custom_[a-f0-9]{16}"); }
    static JSONArray defaults() {
        JSONArray out = new JSONArray();
        for (int i=0;i<IDS.length;i++) {
            String trigger = "touch".equals(IDS[i]) ? "click1" : Arrays.asList("walk_left","walk_right","drag").contains(IDS[i]) ? IDS[i] : "manual";
            try { out.put(new JSONObject().put("id",IDS[i]).put("name",NAMES[i]).put("trigger",trigger).put("probability",100).put("holdMs",1000).put("fps",8).put("durationMs",4500)); }
            catch (JSONException e) { throw new IllegalStateException(e); }
        }
        return out;
    }
    static JSONArray merge(JSONArray saved,JSONArray deleted) throws JSONException {
        Set<String> removed=new HashSet<>();for(int i=0;i<deleted.length();i++)removed.add(deleted.optString(i));
        LinkedHashMap<String,JSONObject> items=new LinkedHashMap<>();JSONArray defaults=defaults();
        for(int i=0;i<defaults.length();i++){JSONObject r=defaults.getJSONObject(i);if(!removed.contains(r.getString("id")))items.put(r.getString("id"),r);}
        // The previous shared idle edge image remains a fallback for each directional slot.
        for(int i=0;i<saved.length();i++)try{
            JSONObject r=validate(migrateTrigger(saved.getJSONObject(i)));String id=r.getString("id");
            if("edge_talk".equals(id))continue;
            if("edge_idle".equals(id)){for(String side:new String[]{"edge_left","edge_right"})if(!removed.contains(side))items.put(side,validate(new JSONObject(r.toString()).put("id",side).put("name",side.equals("edge_left")?"贴边 · 左侧":"贴边 · 右侧")));}
            else if(!removed.contains(id)&&items.size()<64)items.put(id,r);
        }catch(IllegalArgumentException|JSONException ignored){}
        JSONArray out=new JSONArray();for(JSONObject r:items.values())out.put(r);return out;
    }
    private static JSONObject migrateTrigger(JSONObject row) throws JSONException {
        String trigger=row.optString("trigger");
        if("walk".equals(trigger)){
            String name=row.optString("name").trim();
            trigger="向左走".equals(name)?"walk_left":"向右走".equals(name)?"walk_right":"manual";
        }else if(Arrays.asList("feed","sleep","happy","focus").contains(trigger)){
            trigger="manual";
        }
        return trigger.equals(row.optString("trigger"))?row:new JSONObject(row.toString()).put("trigger",trigger);
    }

    static JSONObject validate(JSONObject value) throws JSONException {
        String id=value.getString("id"), name=value.getString("name").trim(), trigger=value.getString("trigger");
        if (!validId(id) || name.isEmpty() || name.length()>40 || !(trigger.matches("click[1-8]") || Arrays.asList("manual","hold","idle","walk_left","walk_right","drag",REPLY).contains(trigger))) throw new IllegalArgumentException("动作名称需 1–40 字，触发方式无效");
        if (id.startsWith("edge_") && !"manual".equals(trigger)) throw new IllegalArgumentException("贴边素材由贴边状态控制，不绑定手势");
        int probability=integer(value,"probability",0,100), hold=integer(value,"holdMs",100,10000), fps=integer(value,"fps",1,60), duration=integer(value,"durationMs",100,120000);
        int scale=value.has("scalePercent")?integer(value,"scalePercent",50,200):100;
        JSONObject result=new JSONObject().put("gifTiming",GifPlayback.require(value.optString("gifTiming","original"))).put("scalePercent",scale).put("id",id).put("name",name).put("trigger",trigger).put("probability",probability).put("holdMs",hold).put("fps",fps).put("durationMs",duration);
        ActionAlignment.copy(ActionAlignment.validate(value),result);return result;
    }
    private static int integer(JSONObject v,String key,int low,int high) throws JSONException {
        Object raw=v.get(key);
        if (!(raw instanceof Number)) throw new IllegalArgumentException("动作参数需要数字");
        double n=((Number)raw).doubleValue(); if (!Double.isFinite(n) || n!=Math.rint(n) || n<low || n>high) throw new IllegalArgumentException("动作参数超出允许范围");
        return (int)n;
    }
    static boolean matches(JSONObject rule,String trigger,long holdMs) { return trigger.equals(rule.optString("trigger")) && (!"hold".equals(trigger) || rule.optLong("holdMs")==holdMs); }
    static JSONObject choose(JSONArray rules,String trigger,long holdMs,Random random) {
        int total=0;
        for(int i=0;i<rules.length();i++) { JSONObject r=rules.optJSONObject(i); if(r!=null && matches(r,trigger,holdMs)) total+=r.optInt("probability"); }
        if(total==0)return null;
        int roll=random.nextInt(Math.max(100,total));
        for(int i=0;i<rules.length();i++) { JSONObject r=rules.optJSONObject(i); if(r!=null && matches(r,trigger,holdMs)) { roll-=r.optInt("probability"); if(roll<0)return r; } }
        return null;
    }
}
