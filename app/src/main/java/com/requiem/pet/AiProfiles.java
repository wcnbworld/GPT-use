package com.requiem.pet;
import org.json.*;

/** Public routing metadata only. Secrets always stay in AiSettings' encrypted host slots. */
final class AiProfiles {
    static JSONObject parse(String value){try{return new JSONObject(value);}catch(Exception invalid){return new JSONObject();}}
    static JSONObject remember(JSONObject profiles,String endpoint,String model,boolean vision,String thinking)throws Exception{
        String scope=AiProvider.scope(endpoint);
        JSONObject host=profiles.optJSONObject(scope);if(host==null)host=new JSONObject();
        JSONArray old=host.optJSONArray("models"),models=new JSONArray();
        models.put(new JSONObject().put("model",model).put("vision",vision).put("thinking",thinking));
        if(old!=null)for(int i=0;i<old.length()&&models.length()<20;i++){
            JSONObject item=old.optJSONObject(i);
            if(item!=null&&!item.optString("model").equals(model))models.put(item);
        }
        host.put("endpoint",AiProtocol.endpoint(endpoint)).put("model",model).put("vision",vision).put("thinking",thinking).put("models",models);
        profiles.put(scope,host);return profiles;
    }
}
