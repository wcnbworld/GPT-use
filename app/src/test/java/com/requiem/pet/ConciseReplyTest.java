package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ConciseReplyTest {
    @Test public void ordinaryRepliesAreConciseWithoutTruncatingDetailOrEvidence()throws Exception{
        JSONObject request=AiProtocol.request("deepseek-flash","自定义人设",new JSONArray(),"详细解释",null,false);
        String system=request.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(system.startsWith("自定义人设"));assertTrue(system.contains("20–80字"));
        assertTrue(system.contains("用户要求详细、步骤或代码时再按需展开"));
        assertTrue(system.contains("缺依据时直说不确定"));assertTrue(system.contains("必要条件"));
        assertEquals(1024,request.getInt("max_tokens"));
        WebSearchProtocol.enrich(request,new JSONArray());
        assertTrue(request.getJSONArray("messages").getJSONObject(0).getString("content").contains("40到100字"));
    }
    @Test public void proactiveIsShortAndKnownDoubaoUsesFastModeUnlessUserOverrides()throws Exception{
        JSONObject request=AiProtocol.request("doubao-seed-2-1-lite-260915","角色",new JSONArray(),"看看",null,true);
        assertTrue(request.getJSONArray("messages").getJSONObject(0).getString("content").contains("20–60字"));
        assertEquals("disabled",request.getJSONObject("thinking").getString("type"));
        AiThinking.apply(request,"https://ark.cn-beijing.volces.com/api/v3/chat/completions","enabled");
        assertEquals("enabled",request.getJSONObject("thinking").getString("type"));
        assertEquals(4096,request.getInt("max_tokens"));
        assertFalse(AiProtocol.request("gpt-4o","角色",new JSONArray(),"你好",null,false).has("thinking"));
    }
}
