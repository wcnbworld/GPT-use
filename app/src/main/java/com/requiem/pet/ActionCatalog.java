package com.requiem.pet;
import android.content.*;
import org.json.*;
import java.util.*;

final class ActionCatalog {
    private final SharedPreferences prefs;
    private final java.util.Map<String,String> cachedSource=new java.util.HashMap<>();
    private final java.util.Map<String,JSONArray> cachedItems=new java.util.HashMap<>();
    ActionCatalog(Context context) {
        prefs=context.getSharedPreferences("action_catalog",Context.MODE_PRIVATE);
        if(!prefs.getBoolean("outsideGestureMigrated",false))try {
            SharedPreferences.Editor e=prefs.edit();
            for(String pack:new String[]{"q","normal"}){
                JSONArray rows=new JSONArray(prefs.getString(pack,"[]"));
                for(int i=0;i<rows.length();i++)if("click4".equals(rows.getJSONObject(i).optString("trigger")))rows.getJSONObject(i).put("trigger","manual");
                e.putString(pack,rows.toString());
            }
            e.putBoolean("outsideGestureMigrated",true).commit();
        }catch(JSONException ignored) { /* Keep damaged source untouched. */ }
    }
    synchronized JSONArray items(String pack) {
        try {
            String raw=prefs.getString(pack,"[]"),deleted=prefs.getString(pack+"_deleted","[]");
            String source=raw+"|"+deleted;if(source.equals(cachedSource.get(pack)))return cachedItems.get(pack);
            JSONArray out=ActionRules.merge(new JSONArray(raw),new JSONArray(deleted));
            cachedSource.put(pack,source);cachedItems.put(pack,out);return out;
        } catch(Exception ignored) { return ActionRules.defaults(); }
    }
    synchronized JSONObject item(String pack,String id) {
        JSONArray rules=items(pack); for(int i=0;i<rules.length();i++) if(id.equals(rules.optJSONObject(i).optString("id"))) return rules.optJSONObject(i);
        return null;
    }
    boolean contains(String pack,String id) { return Appearance.valid(pack) && item(pack,id)!=null; }
    synchronized JSONObject snapshot() throws JSONException {
        JSONObject out=new JSONObject(); for(String pack:new String[]{"q","normal"}) out.put(pack,new JSONObject().put("title",prefs.getString(pack+"_title",Appearance.name(pack))).put("items",items(pack)));
        return out;
    }
    synchronized void change(JSONObject command) throws Exception {
        String pack=command.getString("pack"); if(!Appearance.valid(pack))throw new IllegalArgumentException("形象无效");
        if("title".equals(command.optString("operation"))) {
            String title=command.getString("title").trim(); if(title.isEmpty()||title.length()>40)throw new IllegalArgumentException("动作库名称需要 1–40 字");
            if(!prefs.edit().putString(pack+"_title",title).commit())throw new IllegalStateException("保存失败"); return;
        }
        JSONArray prior=items(pack), next=new JSONArray(); String id=command.optString("id");
        boolean deleting="delete".equals(command.optString("operation"));
        if(deleting && item(pack,id)==null)throw new IllegalArgumentException("动作已删除，请刷新");
        JSONObject value=null;
        if(!deleting) {
            if(id.isEmpty()) { if(prior.length()>=64)throw new IllegalArgumentException("每套最多 64 个动作"); id="custom_"+UUID.randomUUID().toString().replace("-","").substring(0,16); }
            else if(item(pack,id)==null)throw new IllegalArgumentException("动作已删除，请刷新");
            if("click4".equals(command.optString("trigger")))throw new IllegalArgumentException("四连击已用于看看外面，请选择其他触发方式");
            JSONObject merged=new JSONObject(command.toString()).put("id",id);JSONObject old=item(pack,id);
            if("alignment".equals(command.optString("operation"))){if(old==null)throw new IllegalArgumentException("动作已删除");merged=new JSONObject(old.toString());ActionAlignment.copy(ActionAlignment.validate(command),merged);}
            else if(old!=null)for(String key:ActionAlignment.KEYS)if(!merged.has(key)&&old.has(key))merged.put(key,old.get(key));
            value=ActionRules.validate(merged);
        }
        boolean found=false;
        for(int i=0;i<prior.length();i++) {JSONObject item=prior.getJSONObject(i); if(id.equals(item.getString("id"))) {found=true;if(!deleting)next.put(value);} else next.put(item);}
        if(!found&&!deleting)next.put(value);
        JSONArray deleted=new JSONArray(prefs.getString(pack+"_deleted","[]"));if(deleting)deleted.put(id);
        if(!prefs.edit().putString(pack,next.toString()).putString(pack+"_deleted",deleted.toString()).commit())throw new IllegalStateException("动作保存失败");
    }
}
