package com.requiem.pet;
import android.content.SharedPreferences;
import java.util.*;
/** Persist only missing defaults. No version-based reset and no separate copy of user settings. */
final class SettingsDefaults {
    static boolean fill(SharedPreferences prefs,Map<String,?> defaults){
        Map<String,Object> added=SettingsUpgradePolicy.missing(prefs.getAll(),defaults);
        if(added.isEmpty())return true;
        SharedPreferences.Editor edit=prefs.edit();put(edit,added);return edit.commit();
    }
    static void put(SharedPreferences.Editor edit,Map<String,?> values){
        for(Map.Entry<String,?> e:values.entrySet()){
            Object v=e.getValue();String k=e.getKey();
            if(v instanceof String)edit.putString(k,(String)v);
            else if(v instanceof Boolean)edit.putBoolean(k,(Boolean)v);
            else if(v instanceof Integer)edit.putInt(k,(Integer)v);
            else if(v instanceof Long)edit.putLong(k,(Long)v);
            else if(v instanceof Float)edit.putFloat(k,(Float)v);
            else if(v instanceof Set<?>){Set<String> copy=new HashSet<>();for(Object item:(Set<?>)v)if(item instanceof String)copy.add((String)item);edit.putStringSet(k,copy);}
        }
    }
}
