package com.requiem.pet;
import org.junit.Test;
import java.util.Arrays;
import org.json.*;
import java.util.Random;
import static org.junit.Assert.*;
public class ActionRulesTest {
    private JSONObject rule(String id,String event,int probability)throws Exception {return new JSONObject().put("id",id).put("name","自定义动作").put("trigger",event).put("probability",probability).put("holdMs",1000).put("fps",12).put("durationMs",3000);}
    private Random roll(int n){return new Random(){@Override public int nextInt(int bound){assertTrue(n<bound);return n;}};}
    @Test public void twoAppearancePacksKeepLegacyAndCustomKeysSeparate(){String id="custom_0123456789abcdef";assertEquals(id,Appearance.key("q",id));assertEquals("normal:"+id,Appearance.key("normal",id));assertTrue(ActionRules.validId("edge_idle"));assertFalse(ActionRules.validId("revision"));}
    @Test public void probabilityZeroAndRemainingChanceDoNotProduceAnAction()throws Exception {JSONArray rs=new JSONArray().put(rule("touch","click1",0));assertNull(ActionRules.choose(rs,"click1",0,roll(0)));rs=new JSONArray().put(rule("touch","click1",25));assertNotNull(ActionRules.choose(rs,"click1",0,roll(24)));assertNull(ActionRules.choose(rs,"click1",0,roll(25)));assertNull(ActionRules.choose(rs,"click1",0,roll(99)));}
    @Test public void sameTriggerWeightsChooseOneAndNeverChooseAnotherEvent()throws Exception {JSONArray rs=new JSONArray().put(rule("touch","click1",100)).put(rule("happy","click1",100)).put(rule("walk","click2",100));assertEquals("touch",ActionRules.choose(rs,"click1",0,roll(99)).getString("id"));assertEquals("happy",ActionRules.choose(rs,"click1",0,roll(100)).getString("id"));assertEquals("walk",ActionRules.choose(rs,"click2",0,roll(0)).getString("id"));}
    @Test public void holdsAreMatchedAtTheirExactThreshold()throws Exception {JSONArray rs=new JSONArray().put(rule("touch","hold",100)).put(rule("happy","hold",100).put("holdMs",2000));assertEquals("touch",ActionRules.choose(rs,"hold",1000,roll(0)).getString("id"));assertEquals("happy",ActionRules.choose(rs,"hold",2000,roll(0)).getString("id"));assertNull(ActionRules.choose(rs,"hold",1500,roll(0)));}
    @Test(expected=IllegalArgumentException.class)public void invalidProbabilityRejected()throws Exception {ActionRules.validate(rule("touch","click1",101));}
    @Test(expected=IllegalArgumentException.class)public void fractionalFpsRejected()throws Exception {ActionRules.validate(rule("touch","click1",100).put("fps",8.5));}
    @Test(expected=IllegalArgumentException.class)public void edgeArtworkCannotInterceptGestures()throws Exception {ActionRules.validate(rule("edge_idle","click1",100));}
    @Test public void defaultsContainBothEdgeSlotsAndKeepOriginalActions()throws Exception {assertEquals(12,ActionRules.defaults().length());assertEquals("idle",ActionRules.defaults().getJSONObject(0).getString("id"));assertEquals("edge_right",ActionRules.defaults().getJSONObject(9).getString("id"));for(int i=0;i<12;i++)ActionRules.validate(ActionRules.defaults().getJSONObject(i));}
    @Test public void deletingBasicActionsSurvivesMergingSavedCatalog()throws Exception {
        JSONArray merged=ActionRules.merge(ActionRules.defaults(),new JSONArray().put("idle").put("touch").put("edge_left"));
        assertEquals(9,merged.length());assertNull(ActionRules.choose(merged,"click1",0,roll(0)));
        for(int i=0;i<merged.length();i++)assertFalse(Arrays.asList("idle","touch","edge_left").contains(merged.getJSONObject(i).getString("id")));
    }
    @Test public void legacyEdgeMigrationHasTwoSidesAndNoSpeakingAction()throws Exception {
        JSONArray merged=ActionRules.merge(new JSONArray().put(rule("edge_idle","manual",100)).put(rule("edge_talk","manual",100)),new JSONArray());
        assertEquals(12,merged.length());assertEquals("edge_left",merged.getJSONObject(8).getString("id"));assertEquals("edge_right",merged.getJSONObject(9).getString("id"));
    }
    @Test public void replySelectsOnlyBoundActionsAndRespectsProbability()throws Exception {
        JSONObject reply=ActionRules.validate(rule("custom_0123456789abcdef","reply",40).put("name","说话"));
        JSONArray items=new JSONArray().put(reply).put(rule("touch","click1",100));
        assertEquals(reply,ActionRules.choose(items,"reply",0,roll(39)));
        assertNull(ActionRules.choose(items,"reply",0,roll(40)));
        assertEquals("touch",ActionRules.choose(items,"click1",0,roll(0)).getString("id"));
    }
    @Test public void retiredBindingsKeepTheActionAndAllPlaybackSettings()throws Exception {
        String[] old={"feed","sleep","happy","walk","focus"};
        JSONArray saved=new JSONArray();
        for(String id:old)saved.put(rule(id,id,42).put("scalePercent",130).put("gifTiming","uniform"));
        saved.put(rule("custom_0123456789abcdef","walk",65).put("name","向左走"));
        JSONArray merged=ActionRules.merge(saved,new JSONArray());
        for(String id:old){
            assertNull(ActionRules.choose(merged,id,0,roll(0)));
            assertThrows(IllegalArgumentException.class,()->ActionRules.validate(rule(id,id,100)));
            JSONObject action=null;
            for(int i=0;i<merged.length();i++)if(id.equals(merged.getJSONObject(i).getString("id")))action=merged.getJSONObject(i);
            assertNotNull(action);
            assertEquals("manual",action.getString("trigger"));
            assertEquals(42,action.getInt("probability"));
            assertEquals(130,action.getInt("scalePercent"));
            assertEquals("uniform",action.getString("gifTiming"));
        }
        assertEquals("walk_left",merged.getJSONObject(12).getString("trigger"));
    }
}
