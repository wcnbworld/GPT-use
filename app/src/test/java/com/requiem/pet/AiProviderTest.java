package com.requiem.pet;

import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;

public class AiProviderTest {
    @Test public void destinationScopesNeverShareKeysBetweenProviders(){
        assertEquals("deepseek",AiProvider.identify("https://api.deepseek.com"));
        assertEquals("openai",AiProvider.identify("https://api.openai.com/v1"));
        assertEquals("doubao",AiProvider.identify("https://ark.cn-beijing.volces.com/api/v3"));
        assertEquals("custom",AiProvider.identify("https://api.openai.com.example.com/v1"));
        assertNotEquals(AiProvider.scope("https://api.deepseek.com"),AiProvider.scope("https://api.openai.com/v1"));
        assertNotEquals(AiProvider.scope("https://api.openai.com"),AiProvider.scope("https://api.openai.com:8443"));
        assertEquals("https://ark.cn-beijing.volces.com/api/v3/chat/completions",AiProtocol.endpoint("https://ark.cn-beijing.volces.com/api/v3"));
    }
    @Test public void openaiImagesDoNotReceiveDeepseekOnlyThinkingParameters() throws Exception {
        JSONObject body=AiProtocol.request("gpt-4o-mini","角色",new JSONArray(),"看画面","abc",false,"",true);
        assertFalse(body.has("thinking"));assertEquals(1280,body.getInt("max_tokens"));
        assertEquals("image_url",body.getJSONArray("messages").getJSONObject(1).getJSONArray("content").getJSONObject(1).getString("type"));
        JSONObject newer=AiProtocol.request("gpt-5-mini","角色",new JSONArray(),"你好",null,false);
        assertFalse(newer.has("max_tokens"));assertTrue(newer.has("max_completion_tokens"));assertFalse(newer.has("thinking"));
    }
    @Test public void arkEndpointIdsCanExplicitlyEnableVisionWithoutGuessing() throws Exception {
        assertFalse(AiProtocol.vision("ep-202610120001-abc"));
        try{AiProtocol.request("ep-202610120001-abc","角色",new JSONArray(),"看画面","abc",false);fail();}catch(IllegalArgumentException expected){}
        JSONObject body=AiProtocol.request("ep-202610120001-abc","角色",new JSONArray(),"看画面","abc",false,"",false,true);
        assertEquals("ep-202610120001-abc",body.getString("model"));assertFalse(body.has("thinking"));
        assertTrue(body.getJSONArray("messages").getJSONObject(1).get("content") instanceof JSONArray);
    }
}
