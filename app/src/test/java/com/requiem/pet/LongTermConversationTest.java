package com.requiem.pet;

import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;

public class LongTermConversationTest {
    @Test public void learnedFactSurvivesEmptyChatHistoryAndIsAvailableToNextRequest() throws Exception {
        MemoryBook book = new MemoryBook("{}"); long revision = book.revision();
        String user = "叫我小林，我喜欢科幻小说";
        JSONObject first = AiProtocol.request("deepseek-flash", "温柔自然", new JSONArray(), user, null, false, book.context(), true);
        AiHttpClient client = new AiHttpClient((endpoint, key, body) -> {
            assertEquals(2, body.optJSONArray("messages").length());
            return JsonData.object("reply", "小林，科幻里有很多值得聊的点。", "memories", new JSONArray()
                .put(JsonData.object("text", "称呼用户小林", "evidence", "叫我小林"))
                .put(JsonData.object("text", "用户喜欢科幻小说", "evidence", "我喜欢科幻小说"))).toString();
        });
        AiTurn turn = AiTurn.parse(client.send("https://api.deepseek.com", "test-placeholder", first), true);
        book.learn(turn, user, revision, 1);
        assertEquals(2, book.available().length());
        MemoryBook reopened = new MemoryBook(book.serialize());
        JSONObject next = AiProtocol.request("deepseek-flash", "温柔自然", new JSONArray(), "还记得我喜欢什么吗", null, false, reopened.context(), true);
        String context = next.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(context.contains("小林")); assertTrue(context.contains("科幻小说"));
        assertFalse(turn.reply.contains("evidence"));
        reopened.clear();
        next = AiProtocol.request("deepseek-flash", "温柔自然", new JSONArray(), "聊聊", null, false, reopened.context(), true);
        assertFalse(next.getJSONArray("messages").getJSONObject(0).getString("content").contains("小林"));
    }
}
