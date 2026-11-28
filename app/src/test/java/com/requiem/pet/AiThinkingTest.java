package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class AiThinkingTest {
    final String ark="https://ark.cn-beijing.volces.com/api/v3/chat/completions";
    @Test public void explicitModesWorkForUserModelAndEpEndpoints()throws Exception{
        for(String model:new String[]{"doubao-seed-2-1-lite-260915","ep-test-placeholder"}){
            JSONObject body=AiProtocol.request(model,"角色",new JSONArray(),"看看", "jpeg",true,"",false,true);
            AiThinking.apply(body,ark,"disabled");assertEquals("disabled",body.getJSONObject("thinking").getString("type"));
            AiThinking.apply(body,ark,"enabled");assertEquals("enabled",body.getJSONObject("thinking").getString("type"));
            assertEquals(4096,body.getInt("max_tokens"));
        }
    }
    @Test public void defaultReallyUsesArkDefaultAndFastBudgetRemainsUntouched()throws Exception{
        JSONObject body=new JSONObject().put("thinking",new JSONObject().put("type","disabled")).put("max_tokens",160);
        AiThinking.apply(body,ark,"default");assertFalse(body.has("thinking"));assertEquals(160,body.getInt("max_tokens"));
        AiThinking.apply(body,ark,"disabled");assertEquals(160,body.getInt("max_tokens"));
    }
    @Test public void VendorParametersNeverReachOtherHosts()throws Exception{
        for(String host:new String[]{"https://api.openai.com/v1","https://example.com/v1","https://ark.cn-beijing.volces.com.example.com/v3"}){
            JSONObject body=new JSONObject();AiThinking.apply(body,host,"default");assertFalse(body.has("thinking"));
            for(String mode:new String[]{"enabled","disabled","invalid"}){
                try{AiThinking.apply(body,host,mode);fail();}catch(IllegalArgumentException expected){}
                assertFalse(body.has("thinking"));
            }
        }
    }
}
