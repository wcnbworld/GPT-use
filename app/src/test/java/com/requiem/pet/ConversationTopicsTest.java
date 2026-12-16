package com.requiem.pet;

import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;

public class ConversationTopicsTest {
    private final long now = 1_700_000_000_000L;
    @Test public void startupCooldownFailureAndClockRollbackDoNotSpamRequests() {
        ConversationTopics topics = new ConversationTopics("{}", now);
        assertFalse(topics.eligible(now, 1800)); assertTrue(topics.eligible(now + 30 * 60000, 1800));
        topics.attempted(now + 30 * 60000);
        assertFalse(topics.eligible(now + 31 * 60000, 1800));
        assertFalse(topics.eligible(now - 60000, 1800));
    }
    @Test public void manualTopicIsContinuedOnceThenANewTopicIsSelected() {
        ConversationTopics topics = new ConversationTopics("{}", now);
        JSONArray history = new JSONArray().put(JsonData.object("role", "user", "content", "我最近在看科幻小说，想聊聊故事结构", "time", now));
        ConversationTopics.Topic first = topics.choose(history, new JSONArray(), now);
        assertTrue(first.key.startsWith("chat:"));
        topics.completed(first, true, now);
        ConversationTopics.Topic next = topics.choose(history, new JSONArray(), now + 30 * 60000);
        assertNotEquals(first.key, next.key); assertTrue(next.prompt.contains("不附带截图"));
    }
    @Test public void staleScreensAndSyntheticProactiveMessagesAreNotContinuedAsUserTopics() {
        ConversationTopics topics = new ConversationTopics("{}", now);
        for (String text : new String[]{"[共享画面] 这是什么", "[主动陪伴] 接着聊聊", "嗯"}) {
            JSONArray history = new JSONArray().put(JsonData.object("role", "user", "content", text, "time", now));
            assertTrue(topics.choose(history, new JSONArray(), now).key.startsWith("new:"));
        }
        JSONArray old = new JSONArray().put(JsonData.object("role", "user", "content", "昨天的一个很长的话题", "time", now - 25 * 60 * 60000));
        assertTrue(topics.choose(old, new JSONArray(), now).key.startsWith("new:"));
    }
    @Test public void memoriesCanProvideASeparateTopicWithoutPretendingToSeeTheScreen() {
        ConversationTopics topics = new ConversationTopics("{}", now);
        JSONArray memories = new JSONArray().put(JsonData.object("id", "m1", "text", "用户喜欢科幻小说"));
        ConversationTopics.Topic topic = topics.choose(new JSONArray(), memories, now);
        assertEquals("memory:m1", topic.key); assertTrue(topic.prompt.contains("科幻小说"));
        assertTrue(topic.prompt.contains("不点评桌面"));
        topics.completed(topic, false, now);
        assertNotEquals(topic.key, topics.choose(new JSONArray(), memories, now).key);
    }
    @Test public void twoUnansweredMessagesPauseAndInteractionResumesAfterCooldown() {
        ConversationTopics topics = new ConversationTopics("{}", now);
        for (int i = 0; i < 2; i++) {
            long time = now + (i + 1) * 30 * 60000L;
            topics.attempted(time); topics.completed(topics.choose(new JSONArray(), new JSONArray(), time), true, time);
        }
        assertFalse(topics.eligible(now + 4 * 30 * 60000L, 1800));
        topics = new ConversationTopics(topics.serialize(), now + 4 * 30 * 60000L);
        assertFalse(topics.eligible(now + 5 * 30 * 60000L, 1800));
        topics.engaged(now + 5 * 30 * 60000L);
        assertTrue(topics.eligible(now + 6 * 30 * 60000L, 1800));
    }
    @Test public void silencedTopicsRotatePersistAndEventuallyExpire() {
        ConversationTopics topics = new ConversationTopics("{}", now);
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (int i = 0; i < 100; i++) {
            ConversationTopics.Topic topic = topics.choose(new JSONArray(), new JSONArray(), now);
            if(topic==null)break; assertTrue(keys.add(topic.key)); topics.completed(topic, false, now);
        }
        assertTrue(keys.size()>=30);
        assertNull(topics.choose(new JSONArray(), new JSONArray(), now));
        topics = new ConversationTopics(topics.serialize(), now + 60 * 60000L);
        assertNull(topics.choose(new JSONArray(), new JSONArray(), now + 60 * 60000L));
        assertNotNull(topics.choose(new JSONArray(), new JSONArray(), now + 25 * 60 * 60000L));
    }
    @Test public void proactiveTopicsFilterOldMemoriesAndCanShareStoryChapters() {
        ConversationTopics topics = new ConversationTopics("{}", now);
        JSONArray oldMem = new JSONArray().put(JsonData.object("id", "old1", "text", "三个月前的旧记忆", "updatedAt", now - 30L * 24 * 3600_000L));
        JSONObject story = JsonData.object("key", "story:ch-3", "title", "海港夜雨", "excerpt", "小雅在灯塔下捡到了那枚旧铜钥匙。");
        ConversationTopics.Topic picked = topics.choose(new JSONArray(), oldMem, story, now);
        assertEquals("story:ch-3", picked.key);
        assertTrue(picked.prompt.contains("海港夜雨"));
        assertFalse(picked.prompt.contains("三个月前的旧记忆"));
    }
}
