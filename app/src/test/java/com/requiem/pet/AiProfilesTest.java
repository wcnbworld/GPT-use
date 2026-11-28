package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AiProfilesTest {
    @Test public void HostsRetainSeparateModelFlagsAndNewestSelection()throws Exception{
        JSONObject profiles=new JSONObject();
        AiProfiles.remember(profiles,"https://ark.cn-beijing.volces.com/api/v3","doubao-seed-2-1-lite-260915",true,"disabled");
        AiProfiles.remember(profiles,"https://api.deepseek.com","deepseek-flash",true,"default");
        AiProfiles.remember(profiles,"https://ark.cn-beijing.volces.com/api/v3","ep-another",false,"enabled");
        JSONObject ark=profiles.getJSONObject("ark.cn-beijing.volces.com");
        assertEquals("ep-another",ark.getString("model"));assertEquals(2,ark.getJSONArray("models").length());
        JSONObject old=ark.getJSONArray("models").getJSONObject(1);
        assertEquals("disabled",old.getString("thinking"));assertTrue(old.getBoolean("vision"));
        assertEquals("deepseek-flash",profiles.getJSONObject("api.deepseek.com").getString("model"));
        assertFalse(profiles.toString().contains("secret"));
    }
    @Test public void ModelHistoryIsBoundedDeduplicatedAndPortsSeparate()throws Exception{
        JSONObject profiles=new JSONObject();
        for(int i=0;i<25;i++)AiProfiles.remember(profiles,"https://example.com:8443/v1","model-"+i,true,"default");
        AiProfiles.remember(profiles,"https://example.com:8443/v1","model-24",false,"default");
        assertEquals(20,profiles.getJSONObject("example.com:8443").getJSONArray("models").length());
        AiProfiles.remember(profiles,"https://example.com/v1","other",true,"default");assertEquals(2,profiles.length());
        assertFalse(profiles.getJSONObject("example.com:8443").getJSONArray("models").getJSONObject(0).getBoolean("vision"));
        assertEquals(0,AiProfiles.parse("broken").length());
    }
    @Test public void WatchJudgmentIsSubjectiveButGrounded(){
        String prompt=TogetherWatchPolicy.prompt();
        assertTrue(prompt.contains("我更偏向"));assertTrue(prompt.contains("不必劝买"));
        assertTrue(prompt.contains("单次购买或浏览不代表偏好"));assertTrue(prompt.contains("不要假装有真实试用"));
        assertTrue(prompt.contains("20–50字"));
    }
}
