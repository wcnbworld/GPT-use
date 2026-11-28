package com.requiem.pet;
import java.util.*;
/** Existing user values win, including false, zero, empty strings and empty app selections. */
final class SettingsUpgradePolicy {
    static Map<String,Object> defaults(Object... pairs){
        if(pairs.length%2!=0)throw new IllegalArgumentException("Default key/value mismatch");
        Map<String,Object> out=new LinkedHashMap<>();for(int i=0;i<pairs.length;i+=2)out.put((String)pairs[i],pairs[i+1]);return out;
    }
    static Map<String,Object> missing(Map<String,?> existing,Map<String,?> defaults){
        Map<String,Object> out=new LinkedHashMap<>();
        for(Map.Entry<String,?> e:defaults.entrySet())if(!existing.containsKey(e.getKey()))out.put(e.getKey(),e.getValue());
        return out;
    }
    static Map<String,Object> legacyCredential(Map<String,?> existing,String scope){
        Map<String,Object> out=new LinkedHashMap<>();
        if(existing.containsKey("secret:"+scope)||existing.containsKey("iv:"+scope))return out;
        Object secret=existing.get("secret"),iv=existing.get("iv");
        if(secret instanceof String&&iv instanceof String&&!((String)secret).isEmpty()&&!((String)iv).isEmpty()){
            out.put("secret:"+scope,secret);out.put("iv:"+scope,iv);
        }
        return out;
    }
}
