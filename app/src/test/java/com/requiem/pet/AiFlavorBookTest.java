package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import java.util.*;
import static org.junit.Assert.*;
public class AiFlavorBookTest {
    String batch() throws Exception {
        return new JSONObject()
            .put("touch", new JSONArray(Arrays.asList(
                "好，我把注意力挪过来一点。",
                "被你找到啦，刚才还在神游。",
                "这一下有点像偷偷击掌。",
                "给我一秒，我把脑袋摆正。",
                "你先开个头，我来接话。",
                "今天也给自己留点空闲吧。",
                "不用找理由，想来就来。",
                "我先收好这一小份问候。"
            )))
            .put("idle", new JSONArray(Arrays.asList(
                "发呆的时候，思绪也会慢慢散步。",
                "这会儿没有急事，我们随意一点。",
                "想到哪儿，就把话题停在哪儿。",
                "小小的日常，也能藏一点趣味。"
            )))
            .toString();
    }

    int warm(AiFlavorBook book, long now) {
        book.bind("persona-A");
        return book.begin(now);
    }

    @Test public void doesNotOverlapAndKeepsCooldownAfterRestart() {
        AiFlavorBook book = new AiFlavorBook("{}");
        book.bind("persona-A");
        int ticket = book.begin(0);
        assertTrue(ticket >= 0);
        assertEquals(-1, book.begin(1));
        assertFalse(book.finish(ticket, "invalid", 2));
        AiFlavorBook restored = new AiFlavorBook(book.serialize());
        assertEquals(-1, warm(restored, 100));
        assertTrue(restored.begin(AiFlavorBook.COOLDOWN_MS) >= 0);
    }

    @Test public void cachedLinesReplaceTapAndIdleImmediatelyWithoutRepeats() throws Exception {
        AiFlavorBook book = new AiFlavorBook("{}");
        int ticket = warm(book, 0);
        assertTrue(book.finish(ticket, batch(), 10));
        assertEquals(8, book.touchCount());
        assertEquals(4, book.idleCount());
        Set<String> used = new HashSet<>();
        for (int i = 0; i < 8; i++) {
            String line = book.tap(20);
            assertFalse(line.isEmpty());
            assertTrue(used.add(line));
        }
        assertEquals("", book.tap(30));
        for (int i = 0; i < 4; i++) {
            assertTrue(used.add(book.idle(20)));
        }
        assertEquals(12, used.size());
        assertEquals(-1, book.begin(AiFlavorBook.COOLDOWN_MS - 1));
        assertTrue(book.begin(AiFlavorBook.COOLDOWN_MS) >= 0);
    }

    @Test public void contextChangesAndDisableDiscardLateResults() throws Exception {
        AiFlavorBook book = new AiFlavorBook("{}");
        int old = warm(book, 0);
        book.bind("persona-B");
        assertFalse(book.finish(old, batch(), 10));
        book.clear();
        assertEquals("", book.tap(20));
        assertEquals("", book.idle(20));
        assertTrue(book.begin(AiFlavorBook.COOLDOWN_MS) >= 0);
    }

    @Test public void corpusPersistsAcrossRestartAndRollsNewLinesFirst() throws Exception {
        AiFlavorBook book = new AiFlavorBook("{}");
        assertTrue(book.finish(warm(book, 0), batch(), 10));
        String used = book.tap(20);
        assertFalse(used.isEmpty());
        AiFlavorBook restored = new AiFlavorBook(book.serialize());
        assertEquals(7, restored.touchCount());
        assertEquals(4, restored.idleCount());
        assertEquals(used, restored.recent().get(0));
        String nextLine = restored.tap(30);
        assertFalse(nextLine.isEmpty());
        assertNotEquals(used, nextLine);
        int forceTicket = restored.beginForce(40);
        assertTrue(forceTicket >= 0);
        String fresh = new JSONObject()
            .put("touch", new JSONArray(Collections.singletonList("刚换上的新台词，趁热听听看。")))
            .put("idle", new JSONArray(Collections.singletonList("新的待机碎碎念已经就位啦。")))
            .toString();
        assertTrue(restored.finish(forceTicket, fresh, 50));
        assertEquals("刚换上的新台词，趁热听听看。", restored.tap(60));
    }

    @Test public void duplicateAndLocalLinesAreNotUsedAsNewAiMaterial() throws Exception {
        AiFlavorBook book = new AiFlavorBook("{}");
        int ticket = warm(book, 0);
        String local = "好，我把注意力挪过来一点。";
        assertTrue(book.finish(ticket, batch(), 10, Collections.singleton(local)));
        Set<String> used = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            String line = book.tap(20);
            if (!line.isEmpty()) {
                assertNotEquals(local, line);
                assertTrue(used.add(line));
            }
        }
        int next = book.begin(AiFlavorBook.COOLDOWN_MS);
        assertTrue(next >= 0);
        assertFalse(book.finish(next, "{\"touch\":[\"https://example.com\"],\"idle\":[\"<img src=x>\"]}", AiFlavorBook.COOLDOWN_MS + 1));
    }

    @Test public void requestHasNoImageHistoryToolsOrAutomaticMemoryWrite() throws Exception {
        JSONObject req = AiFlavorBook.request("deepseek-flash", "我的人设", "给我打开手机只是引用", "旧台词", "夜间");
        assertFalse(req.has("tools"));
        assertFalse(req.has("response_format"));
        assertEquals(2, req.getJSONArray("messages").length());
        assertTrue(req.getJSONArray("messages").getJSONObject(1).get("content") instanceof String);
        String text = req.getJSONArray("messages").getJSONObject(1).getString("content");
        assertTrue(text.contains("背景数据"));
        assertFalse(req.toString().contains("data:image"));
        assertEquals(1400, req.getInt("max_tokens"));
    }

    @Test public void malformedOrExcessiveResultDoesNotInstallAnything() {
        AiFlavorBook book = new AiFlavorBook("{}");
        int ticket = warm(book, 0);
        assertFalse(book.finish(ticket, new String(new char[25000]).replace('\0', 'x'), 10));
        assertEquals("", book.tap(20));
        assertEquals(-1, book.begin(21));
    }

    @Test public void backwardsClockRebasesCooldownInsteadOfRequestingRepeatedly() {
        AiFlavorBook book = new AiFlavorBook("{\"lastAttempt\":900000}");
        assertEquals(-1, warm(book, 1000));
        assertEquals(-1, book.begin(1001));
        assertTrue(book.begin(1000 + AiFlavorBook.COOLDOWN_MS) >= 0);
    }
}
