package com.requiem.pet;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** Two local route bundles. Credentials remain encrypted in the existing credential stores. */
final class ApiSchemeStore {
    private static final Object LOCK=new Object();
    private final SharedPreferences control,daily,watch,search;
    ApiSchemeStore(Context c){this(c.getSharedPreferences("api-schemes",0),c.getSharedPreferences("ai-settings",0),c.getSharedPreferences("ai-settings-watch",0),c.getSharedPreferences("web-search",0));}
    ApiSchemeStore(SharedPreferences control,SharedPreferences daily,SharedPreferences watch,SharedPreferences search){this.control=control;this.daily=daily;this.watch=watch;this.search=search;}
    private JSONObject read()throws JSONException{return new JSONObject(control.getString("state","{}"));}
    private void write(JSONObject state)throws IOException{if(!control.edit().putString("state",state.toString()).commit())throw new IOException("接口方案保存失败，原配置保留");}
    static int slot(int n){if(n<0||n>1)throw new IllegalArgumentException("请选择方案一或方案二");return n;}
    private String name(JSONObject root,int n){JSONObject item=root.optJSONObject("slot"+n);return item==null?"方案"+(n+1):item.optString("name","方案"+(n+1));}
    private void keyCopy(SharedPreferences prefs,String from,String to)throws IOException{
        SharedPreferences.Editor e=prefs.edit();
        if(prefs.contains("secret"+from)&&prefs.contains("iv"+from))e.putString("secret"+to,prefs.getString("secret"+from,"")).putString("iv"+to,prefs.getString("iv"+from,""));
        else e.remove("secret"+to).remove("iv"+to);
        if(!e.commit())throw new IOException("接口凭证保存失败");
    }
    private JSONObject captureRoute(SharedPreferences p,String suffix)throws Exception{
        String endpoint=AiProtocol.endpoint(p.getString("endpoint","https://api.deepseek.com/chat/completions")),model=p.getString("model",AiProtocol.DEFAULT_MODEL);
        String keySlot=":scheme:"+suffix;
        keyCopy(p,":"+AiProvider.scope(endpoint),keySlot);
        return JsonData.object("endpoint",endpoint,"model",model,"vision",p.getBoolean("imageSupport",AiProtocol.vision(model)),"thinking",p.getString("thinking","default"),"keySlot",keySlot,"hasKey",p.contains("secret"+keySlot));
    }
    private JSONObject capture()throws Exception{
        String id=UUID.randomUUID().toString();JSONObject d=captureRoute(daily,id+":daily"),w=captureRoute(watch,id+":watch");
        String keySlot=":scheme:"+id+":search";keyCopy(search,"",keySlot);
        return JsonData.object("daily",d,"watch",w,"search",JsonData.object("enabled",search.getBoolean("enabled",true),"backend",search.getString("backend","deepseek"),"mode",search.getString("mode","auto"),"keySlot",keySlot,"hasKey",search.contains("secret"+keySlot)));
    }
    private void validateKey(SharedPreferences p,JSONObject route)throws Exception{
        String key=route.getString("keySlot");if(!key.matches(":scheme:[A-Za-z0-9:-]{1,100}"))throw new IOException("接口方案凭证索引无效");
        if(route.optBoolean("hasKey")&&(!p.contains("secret"+key)||!p.contains("iv"+key)))throw new IOException("方案凭证缺失，请重新保存此方案");
    }
    private void restoreRoute(SharedPreferences p,JSONObject route)throws Exception{
        String endpoint=AiProtocol.endpoint(route.getString("endpoint")),model=route.getString("model"),thinking=route.getString("thinking");
        AiThinking.require(thinking,endpoint);if(!model.matches("[a-zA-Z0-9._:/-]{1,120}"))throw new IOException("方案模型名称无效");
        String key=route.getString("keySlot"),scope=":"+AiProvider.scope(endpoint);
        SharedPreferences.Editor e=p.edit().putString("endpoint",endpoint).putString("model",model).putBoolean("imageSupport",route.optBoolean("vision")).putString("thinking",thinking);
        e.putString("profiles",AiProfiles.remember(AiProfiles.parse(p.getString("profiles","{}")),endpoint,model,route.optBoolean("vision"),thinking).toString());
        if(route.optBoolean("hasKey"))e.putString("secret"+scope,p.getString("secret"+key,"")).putString("iv"+scope,p.getString("iv"+key,""));
        else e.remove("secret"+scope).remove("iv"+scope);
        if(!e.commit())throw new IOException("接口方案应用失败");
    }
    private void apply(JSONObject routes)throws Exception{
        JSONObject d=routes.getJSONObject("daily"),w=routes.getJSONObject("watch"),s=routes.getJSONObject("search");
        validateKey(daily,d);validateKey(watch,w);validateKey(search,s);
        String backend=s.getString("backend"),mode=s.getString("mode");
        if(!Arrays.asList("deepseek","doubao","doubao-plugin","tavily","google").contains(backend)||!Arrays.asList("auto","explicit","always").contains(mode))throw new IOException("方案搜索配置无效");
        restoreRoute(daily,d);restoreRoute(watch,w);
        SharedPreferences.Editor e=search.edit().putBoolean("enabled",s.optBoolean("enabled")).putString("backend",backend).putString("mode",mode);
        String key=s.getString("keySlot");
        if(s.optBoolean("hasKey"))e.putString("secret",search.getString("secret"+key,"")).putString("iv",search.getString("iv"+key,""));else e.remove("secret").remove("iv");
        if(!e.commit())throw new IOException("搜索方案应用失败");
    }
    void recover()throws Exception{synchronized(LOCK){JSONObject root=read();JSONObject journal=root.optJSONObject("journal");if(journal!=null){apply(journal.getJSONObject("before"));root.remove("journal");root.put("pending",-1);write(root);}gc(root);}}
    void initialize()throws Exception{synchronized(LOCK){JSONObject root=read();if(!root.has("slot0")){root.put("slot0",JsonData.object("name","方案1","routes",capture(),"at",System.currentTimeMillis())).put("active",0).put("pending",-1);write(root);}gc(root);}}
    void save(int n,String label)throws Exception{synchronized(LOCK){slot(n);label=label.trim();if(label.isEmpty()||label.codePointCount(0,label.length())>16)throw new IllegalArgumentException("方案名称需要1–16个字");JSONObject root=read();if(root.optInt("pending",-1)>=0)throw new IllegalArgumentException("请先等待或取消待切换方案");root.put("slot"+n,JsonData.object("name",label,"routes",capture(),"at",System.currentTimeMillis())).put("active",n);write(root);gc(root);}}
    String request(int target)throws Exception{synchronized(LOCK){JSONObject root=read();int active=root.optInt("active"),pending=root.optInt("pending",-1);if(target==-1)target=1-(pending>=0?pending:active);slot(target);if(root.optJSONObject("slot"+target)==null)throw new IllegalArgumentException("请先在聊天与记忆中保存方案"+(target+1));root.put("pending",target==active?-1:target);write(root);return target==active?"已保留 "+name(root,active):"待切换为 "+name(root,target);}}
    boolean recoveryPending(){synchronized(LOCK){try{return read().has("journal");}catch(Exception e){return true;}}}
    boolean pending(){synchronized(LOCK){try{return read().optInt("pending",-1)>=0;}catch(Exception e){return false;}}}
    String applyPending()throws Exception{synchronized(LOCK){JSONObject root=read();int target=root.optInt("pending",-1);if(target<0)return "";slot(target);JSONObject destination=root.getJSONObject("slot"+target).getJSONObject("routes");
        JSONObject before=capture();int active=root.optInt("active");root.getJSONObject("slot"+active).put("routes",before).put("at",System.currentTimeMillis());
        root.put("journal",JsonData.object("before",before));write(root);
        try{apply(destination);root.put("active",target).put("pending",-1);root.remove("journal");write(root);gc(root);return "已切换为 "+name(root,target);}
        catch(Exception failure){
            // Keep the durable journal until rollback succeeds, including after process death.
            JSONObject journal=read();apply(before);journal.put("pending",-1);journal.remove("journal");write(journal);gc(journal);throw failure;
        }
    }}
    private void gc(JSONObject root){
        Set<String> keep=new HashSet<>();collect(root,keep);
        for(SharedPreferences p:new SharedPreferences[]{daily,watch,search}){SharedPreferences.Editor e=p.edit();boolean changed=false;for(String k:p.getAll().keySet())if((k.startsWith("secret:scheme:")||k.startsWith("iv:scheme:"))&&!keep.contains(k.substring(k.indexOf(':')))){e.remove(k);changed=true;}if(changed)e.apply();}
    }
    private void collect(Object value,Set<String> keys){if(value instanceof JSONObject){JSONObject j=(JSONObject)value;for(Iterator<String> i=j.keys();i.hasNext();){String k=i.next();Object v=j.opt(k);if(k.equals("keySlot")&&v instanceof String)keys.add((String)v);else collect(v,keys);}}}
    JSONObject snapshot(){synchronized(LOCK){try{JSONObject root=read();JSONArray slots=new JSONArray();for(int i=0;i<2;i++){JSONObject s=root.optJSONObject("slot"+i),r=s==null?null:s.optJSONObject("routes");slots.put(JsonData.object("name",name(root,i),"saved",s!=null,"at",s==null?0:s.optLong("at"),"dailyModel",r==null?"":r.getJSONObject("daily").optString("model"),"watchModel",r==null?"":r.getJSONObject("watch").optString("model"),"searchBackend",r==null?"":r.getJSONObject("search").optString("backend")));}return JsonData.object("active",root.optInt("active"),"pending",root.optInt("pending",-1),"slots",slots);}catch(Exception e){return JsonData.object("active",0,"pending",-1,"slots",new JSONArray());}}}
    String widgetLabel(){JSONObject s=snapshot();int n=s.optInt("active"),p=s.optInt("pending",-1);JSONObject item=s.optJSONArray("slots").optJSONObject(p>=0?p:n);return (p>=0?"待切换：":"接口：")+(item==null?"方案1":item.optString("name"));}
}
