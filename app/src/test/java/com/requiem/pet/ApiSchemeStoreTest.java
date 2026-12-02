package com.requiem.pet;

import android.content.SharedPreferences;
import org.json.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ApiSchemeStoreTest {
    static final class Prefs implements SharedPreferences {
        final Map<String,Object> data=new HashMap<>();boolean failNext;int failAfter=-1;
        public Map<String,?> getAll(){return new HashMap<>(data);}
        public String getString(String k,String d){return (String)data.getOrDefault(k,d);}
        @SuppressWarnings("unchecked") public Set<String> getStringSet(String k,Set<String> d){return (Set<String>)data.getOrDefault(k,d);}
        public int getInt(String k,int d){return (Integer)data.getOrDefault(k,d);}
        public long getLong(String k,long d){return (Long)data.getOrDefault(k,d);}
        public float getFloat(String k,float d){return (Float)data.getOrDefault(k,d);}
        public boolean getBoolean(String k,boolean d){return (Boolean)data.getOrDefault(k,d);}
        public boolean contains(String k){return data.containsKey(k);}
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
        public Editor edit(){return new Editor(){
            final Map<String,Object> updates=new HashMap<>();boolean clear;
            public Editor putString(String k,String v){updates.put(k,v);return this;}
            public Editor putStringSet(String k,Set<String> v){updates.put(k,v);return this;}
            public Editor putInt(String k,int v){updates.put(k,v);return this;}
            public Editor putLong(String k,long v){updates.put(k,v);return this;}
            public Editor putFloat(String k,float v){updates.put(k,v);return this;}
            public Editor putBoolean(String k,boolean v){updates.put(k,v);return this;}
            public Editor remove(String k){updates.put(k,null);return this;}
            public Editor clear(){clear=true;return this;}
            public boolean commit(){if(failNext||failAfter>0&&--failAfter==0){failNext=false;return false;}if(clear)data.clear();for(Map.Entry<String,Object> e:updates.entrySet())if(e.getValue()==null)data.remove(e.getKey());else data.put(e.getKey(),e.getValue());return true;}
            public void apply(){commit();}
        };}
    }
    final Prefs control=new Prefs(),daily=new Prefs(),watch=new Prefs(),search=new Prefs();
    ApiSchemeStore store(){return new ApiSchemeStore(control,daily,watch,search);}
    void setup()throws Exception{
        daily.edit().putString("endpoint","https://api.openai.com/v1/chat/completions").putString("model","gpt-4o-mini").putString("persona","原有人设").putBoolean("proactive",true).putString("secret:api.openai.com","encrypted-A").putString("iv:api.openai.com","iv-A").commit();
        watch.edit().putString("endpoint","https://api.deepseek.com/chat/completions").putString("model","deepseek-flash").commit();
        search.edit().putString("backend","tavily").putString("mode","explicit").putString("secret","encrypted-search-A").putString("iv","search-iv-A").commit();store().initialize();
    }
    void second()throws Exception{
        daily.edit().putString("model","gpt-4.1-mini").putString("secret:api.openai.com","encrypted-B").putString("iv:api.openai.com","iv-B").commit();
        watch.edit().putString("model","deepseek-chat").commit();search.edit().putString("backend","google").commit();store().save(1,"备用接口");
    }
    @Test public void sameHostDifferentKeysAndAllThreeRoutesSwitchWithoutChangingPersona()throws Exception{
        setup();second();ApiSchemeStore s=store();s.request(0);
        assertEquals("gpt-4.1-mini",daily.getString("model","")); // Requests queue; no partial early application.
        s.applyPending();assertEquals("gpt-4o-mini",daily.getString("model",""));assertEquals("encrypted-A",daily.getString("secret:api.openai.com",""));
        assertEquals("deepseek-flash",watch.getString("model",""));assertEquals("tavily",search.getString("backend",""));assertEquals("encrypted-search-A",search.getString("secret",""));
        assertEquals("原有人设",daily.getString("persona",""));assertTrue(daily.getBoolean("proactive",false));
        s.request(1);s.applyPending();assertEquals("encrypted-B",daily.getString("secret:api.openai.com",""));assertEquals("google",search.getString("backend",""));
        assertFalse(s.snapshot().toString().contains("encrypted-"));assertFalse(s.snapshot().toString().contains("keySlot"));
    }
    @Test public void rapidDoubleTapCancelsQueuedToggleAndUnsavedTargetDoesNotModifyState()throws Exception{
        setup();ApiSchemeStore s=store();String before=control.getString("state","");try{s.request(-1);fail();}catch(IllegalArgumentException expected){}assertEquals(before,control.getString("state",""));
        second();s.request(-1);assertTrue(s.pending());s.request(-1);assertFalse(s.pending());assertEquals(1,s.snapshot().getInt("active"));
    }
    @Test public void partialWriteFailureRestoresBothInterfacesAndSearchBeforeReportingFailure()throws Exception{
        setup();second();ApiSchemeStore s=store();s.request(0);watch.failAfter=2;
        try{s.applyPending();fail();}catch(java.io.IOException expected){}
        assertEquals("gpt-4.1-mini",daily.getString("model",""));assertEquals("encrypted-B",daily.getString("secret:api.openai.com",""));
        assertEquals("deepseek-chat",watch.getString("model",""));assertEquals("google",search.getString("backend",""));assertFalse(s.pending());assertFalse(s.recoveryPending());assertEquals(1,s.snapshot().getInt("active"));
    }
    @Test public void durableJournalRecoversInterruptedSwitchAfterRestart()throws Exception{
        setup();second();JSONObject root=new JSONObject(control.getString("state","{}"));
        root.put("journal",JsonData.object("before",root.getJSONObject("slot1").getJSONObject("routes"))).put("pending",0);control.edit().putString("state",root.toString()).commit();
        daily.edit().putString("model","half-switched").commit();ApiSchemeStore restarted=store();restarted.recover();
        assertEquals("gpt-4.1-mini",daily.getString("model",""));assertEquals("encrypted-B",daily.getString("secret:api.openai.com",""));assertFalse(restarted.pending());assertFalse(restarted.recoveryPending());
    }
    @Test public void savingDoesNotExposeOrLosePreviousSnapshotIfControlWriteFails()throws Exception{
        setup();String before=control.getString("state","");control.failNext=true;
        try{store().save(1,"方案2");fail();}catch(java.io.IOException expected){}
        assertEquals(before,control.getString("state",""));store().recover();assertFalse(store().snapshot().getJSONArray("slots").getJSONObject(1).getBoolean("saved"));
    }
}
