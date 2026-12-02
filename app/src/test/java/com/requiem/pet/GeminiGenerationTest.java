package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class GeminiGenerationTest {
    @Test public void hydrogenUsesLowReasoningAndLeavesRoomForFinalTextInBothTransports()throws Exception {
        final int[] calls={0};
        AiHttpClient client=new AiHttpClient((url,key,body)->{
            calls[0]++;assertEquals("low",body.optString("reasoning_effort"));
            assertEquals(8192,body.optInt("max_tokens"));return "正文";
        });
        String endpoint="https://generativelanguage.googleapis.com/v1beta/openai/chat/completions";
        JSONObject request=AiProtocol.request("gemini-4-hydrogen","角色",new JSONArray(),"看看画面",null,false);
        request.put("max_tokens",160);
        assertEquals("正文",client.send(endpoint,"placeholder",request));
        request.put("max_tokens",160);
        assertEquals("正文",client.sendStreaming(endpoint,"placeholder",request,false,text->{}));
        assertEquals(2,calls[0]);
        assertEquals("LOW",GeminiGeneration.nativeConfig("gemini-4-hydrogen").getJSONObject("thinkingConfig").getString("thinkingLevel"));
    }
    @Test public void legacyFlashLiteCanActuallyDisableReasoningAndLargerCapsAreKept()throws Exception {
        JSONObject request=JsonData.object("model","gemini-2.5-flash-lite","max_tokens",128);
        GeminiGeneration.apply("https://generativelanguage.googleapis.com/v1beta/openai",request);
        assertEquals("none",request.getString("reasoning_effort"));assertEquals(4096,request.getInt("max_tokens"));
        assertEquals(0,GeminiGeneration.nativeConfig("gemini-2.5-flash-lite").getJSONObject("thinkingConfig").getInt("thinkingBudget"));
        request.put("max_tokens",16000);GeminiGeneration.apply("https://generativelanguage.googleapis.com/v1beta/openai",request);
        assertEquals(16000,request.getInt("max_tokens"));
    }
    @Test public void otherProvidersKeepTheirRequestedBudgetsAndThinkingOptions()throws Exception {
        JSONObject request=JsonData.object("model","gemini-4-hydrogen","max_tokens",160);
        String before=request.toString();GeminiGeneration.apply("https://api.openai.com/v1",request);assertEquals(before,request.toString());
        GeminiGeneration.apply("https://generativelanguage.googleapis.com.example.com/v1",request);assertEquals(before,request.toString());
    }
}
