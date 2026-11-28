package com.requiem.pet;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class ChatLocalContextTest {
    @Test public void readsBothChatCategoriesAndParsesKeyword() {
        ChatHistoryQuery both=ChatHistoryQuery.parse("读取你自己的普通和主动聊天记录");
        assertNotNull(both);
        assertEquals("",both.category);
        assertEquals("",both.keyword);
        ChatHistoryQuery filtered=ChatHistoryQuery.parse("帮我查一下我的普通聊天记录里提到过的猫");
        assertNotNull(filtered);
        assertEquals("chat",filtered.category);
        assertEquals("猫",filtered.keyword);
        assertEquals("proactive",ChatHistoryQuery.parse("查看主动聊天记录").category);
        assertNull(ChatHistoryQuery.parse("你想聊猫吗"));
    }

    @Test public void contextKeepsRecentProactiveRepliesAlongsideOrdinaryMessages() throws Exception {
        JSONArray history=new JSONArray();
        history.put(new JSONObject().put("category","proactive").put("role","user").put("content","[主动陪伴]"));
        history.put(new JSONObject().put("category","proactive").put("role","assistant").put("content","之前主动聊过的话"));
        for(int i=0;i<40;i++)history.put(new JSONObject().put("category","chat").put("role","user").put("content","普通"+i));
        JSONArray model=MessageGroups.modelContext(history);
        assertEquals(24,model.length());
        assertEquals("之前主动聊过的话",model.getJSONObject(0).getString("content"));
        assertEquals("普通39",model.getJSONObject(23).getString("content"));
    }

    @Test public void locationUsesOnlyThePublicAreaInNearbySearch() {
        assertTrue(ChatLocationQuery.where("请问我现在在哪里？"));
        assertTrue(ChatLocationQuery.nearby("这边有什么"));
        assertTrue(ChatLocationQuery.nearby("帮我看看附近有什么好吃的"));
        assertFalse(ChatLocationQuery.nearby("这里有什么设置问题？"));
        assertFalse(ChatLocationQuery.nearby("读一下聊天记录"));
        assertEquals("深圳市南山区 周边景点、餐饮和休闲场所",
            ChatLocationQuery.publicSearch("深圳市南山区","这边有什么"));
        assertEquals("深圳市南山区",ChatLocationQuery.locality("深圳市","南山区",null));
    }
}
