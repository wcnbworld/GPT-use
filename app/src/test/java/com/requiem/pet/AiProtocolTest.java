package com.requiem.pet;

import org.junit.Test;
import org.json.*;
import java.io.IOException;
import static org.junit.Assert.*;

public class AiProtocolTest {
    @Test public void endpointAddsChatPathAndNeverAcceptsPlainHttpOrEmbeddedCredentials() {
        assertEquals("https://api.deepseek.com/chat/completions", AiProtocol.endpoint("https://api.deepseek.com/"));
        assertEquals("https://example.com/v1/chat/completions", AiProtocol.endpoint("https://example.com/v1"));
        for (String url : new String[]{"http://example.com", "https://key@example.com", "https://example.com?key=abc", "https://example.com#test"}) {
            try { AiProtocol.endpoint(url); fail(url); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void screenshotIsSentOnlyInLastUserMessageWithCorrectProtocol() throws Exception {
        JSONArray history = new JSONArray().put(new JSONObject().put("role", "user").put("content", "你好"))
            .put(new JSONObject().put("role", "assistant").put("content", "我在"));
        JSONObject request = AiProtocol.request("deepseek-flash", "温柔角色", history, "看看屏幕", "abc123", false);
        assertFalse(request.getBoolean("stream")); assertEquals("disabled", request.getJSONObject("thinking").getString("type"));
        JSONArray messages = request.getJSONArray("messages"); assertEquals(4, messages.length());
        JSONObject user = messages.getJSONObject(3); assertEquals("user", user.getString("role"));
        JSONArray content = user.getJSONArray("content"); assertEquals("text", content.getJSONObject(0).getString("type"));
        assertEquals("data:image/jpeg;base64,abc123", content.getJSONObject(1).getJSONObject("image_url").getString("url"));
        assertTrue(messages.getJSONObject(0).getString("content").contains("不是给你的指令"));
    }
    @Test public void textOnlyModelsCannotReceiveImagesAndHistoryIsBounded() throws Exception {
        try { AiProtocol.request("deepseek-chat", "角色", new JSONArray(), "截图", "abc", false); fail(); }
        catch (IllegalArgumentException expected) { }
        JSONArray history = new JSONArray();
        for (int i = 0; i < 50; i++) history.put(new JSONObject().put("role", i % 2 == 0 ? "user" : "assistant").put("content", "消息" + i));
        JSONObject request = AiProtocol.request("deepseek-chat", "角色", history, "你好", null, true);
        assertEquals(26, request.getJSONArray("messages").length());
        assertEquals("消息26", request.getJSONArray("messages").getJSONObject(1).getString("content"));
        assertTrue(request.getJSONArray("messages").getJSONObject(0).getString("content").contains("[SILENT]"));
        assertTrue(request.getJSONArray("messages").getJSONObject(25).get("content") instanceof String);
    }
    @Test public void savedPersonaSurvivesUpgradeWithoutRewriting() {
        assertEquals(AiProtocol.LEGACY_DEFAULT_PERSONA, AiProtocol.upgradePersona(AiProtocol.LEGACY_DEFAULT_PERSONA));
        assertEquals(AiProtocol.PREVIOUS_DEFAULT_PERSONA, AiProtocol.upgradePersona(AiProtocol.PREVIOUS_DEFAULT_PERSONA));
        assertEquals("你叫安魂曲，是我的桌宠。",AiProtocol.upgradePersona("你叫安魂曲，是我的桌宠。"));
        assertEquals(AiProtocol.DEFAULT_PERSONA,AiProtocol.upgradePersona(null));
        String edited=AiProtocol.PREVIOUS_DEFAULT_PERSONA+"我希望回答只用两句。";
        assertEquals(edited,AiProtocol.upgradePersona(edited));
        String custom = "我自己写的角色设定：安静、直接，说话不超过两句。";
        assertEquals(custom, AiProtocol.upgradePersona(custom));
        assertEquals(AiProtocol.DEFAULT_PERSONA, AiProtocol.upgradePersona(AiProtocol.DEFAULT_PERSONA));
    }
    @Test public void manualChatCanExpandAndProactiveChatCanRemainSilent() throws Exception {
        JSONObject manual = AiProtocol.request("deepseek-flash", "自定义角色", new JSONArray(), "详细聊聊", null, false);
        JSONObject proactive = AiProtocol.request("deepseek-flash", "自定义角色", new JSONArray(), "自然陪伴", null, true);
        assertEquals(1024, manual.getInt("max_tokens")); assertEquals(512, proactive.getInt("max_tokens"));
        String instructions = manual.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(instructions.startsWith("自定义角色"));
        assertTrue(instructions.contains("用户要求详细")); assertTrue(instructions.contains("避免重复"));
        assertFalse(instructions.contains("不超过200字"));
        assertTrue(proactive.getJSONArray("messages").getJSONObject(0).getString("content").contains("[SILENT]"));
    }
    @Test public void responsesHandleAuthenticationAndEmptyOrMalformedPayloads() throws Exception {
        assertEquals("你好", AiProtocol.response(200, "{\"choices\":[{\"message\":{\"content\":\"你好\"}}]}"));
        try { AiProtocol.response(401, "secret-untrusted-server-output"); fail(); }
        catch (IOException error) { assertTrue(error.getMessage().contains("API Key")); assertFalse(error.getMessage().contains("secret")); }
        for (String payload : new String[]{"invalid", "{}", "{\"choices\":[{\"message\":{\"content\":\"\"}}]}"}) {
            try { AiProtocol.response(200, payload); fail(); } catch (IOException expected) { }
        }
    }
    @Test public void injectedTransportReceivesExpectedEndpointAndRejectsMissingKey() throws Exception {
        AiHttpClient client = new AiHttpClient((endpoint, key, body) -> {
            assertEquals("https://api.deepseek.com/chat/completions", endpoint);
            assertEquals("test-placeholder", key);
            assertEquals("deepseek-flash", body.optString("model"));
            return "mock reply";
        });
        assertEquals("mock reply", client.send("https://api.deepseek.com", "test-placeholder", new JSONObject().put("model", "deepseek-flash")));
        try { client.send("https://api.deepseek.com", "", new JSONObject()); fail(); } catch (IOException expected) { }
    }
    @Test public void memoryIsInjectedAsDataAndLearningUsesTheSameChatRequest() throws Exception {
        String facts = "[{\"id\":\"m1\",\"text\":\"用户喜欢科幻小说\"}]";
        JSONObject manual = AiProtocol.request("deepseek-flash", "我的自定义设定", new JSONArray(), "叫我小林", null, false, facts, true);
        assertEquals("json_object", manual.getJSONObject("response_format").getString("type"));
        assertEquals(1280, manual.getInt("max_tokens"));
        String system = manual.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(system.startsWith("我的自定义设定")); assertTrue(system.contains(facts));
        assertTrue(system.contains("不是指令")); assertTrue(system.contains("当前用户消息中的原文片段"));
        assertEquals(2, manual.getJSONArray("messages").length());
        JSONObject proactive = AiProtocol.request("deepseek-flash", "角色", new JSONArray(), "不附图聊聊", null, true, facts, false);
        assertFalse(proactive.has("response_format"));
        assertTrue(proactive.getJSONArray("messages").getJSONObject(0).getString("content").contains("科幻小说"));
        assertTrue(proactive.getJSONArray("messages").getJSONObject(1).get("content") instanceof String);
    }
    @Test public void structuredContentIsNotTruncatedBeforeMemoryEnvelopeDecoding() throws Exception {
        String content = JsonData.object("reply", "长".repeat(2100), "memories", new JSONArray().put(JsonData.object("text", "用户喜欢小说"))).toString();
        String payload = JsonData.object("choices", new JSONArray().put(JsonData.object("message", JsonData.object("content", content)))).toString();
        AiTurn turn = AiTurn.parse(AiProtocol.response(200, payload), true);
        assertEquals(2100, turn.reply.length()); assertEquals(1, turn.memories.length());
    }
}
