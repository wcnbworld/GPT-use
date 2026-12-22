package com.requiem.pet;

import org.junit.Test;
import org.json.*;
import java.util.*;
import static org.junit.Assert.*;

public class ExperienceTest {
    private ProactiveStatus.Input ready() {
        ProactiveStatus.Input in = new ProactiveStatus.Input();
        in.enabled = in.configured = in.running = in.unlocked = in.casual = in.hasTopic = true;
        in.hour = 12; in.now = 10000; in.screenAt = 12000; in.casualAt = 15000;
        return in;
    }
    @Test public void statusUsesLongerWaitAndNewScreensUseTheirOwnDeadline() {
        ProactiveStatus.Input in = ready(); assertEquals(15000, ProactiveStatus.evaluate(in).nextAt);
        in.watching = in.frameReady = in.changed = true;
        assertEquals(12000, ProactiveStatus.evaluate(in).nextAt);
        in.now = 12000; assertEquals("ready", ProactiveStatus.evaluate(in).state);
    }
    @Test public void statusExplainsAllPauseConditionsWithoutAFalseCountdown() {
        ProactiveStatus.Input in = ready(); in.enabled = false; assertEquals("disabled", ProactiveStatus.evaluate(in).state);
        in = ready(); in.configured = false; assertEquals("key", ProactiveStatus.evaluate(in).state);
        in = ready(); in.running = false; assertEquals("service", ProactiveStatus.evaluate(in).state);
        in = ready(); in.unlocked = false; assertEquals("locked", ProactiveStatus.evaluate(in).state);
        in = ready(); in.hour = 23; assertEquals("night", ProactiveStatus.evaluate(in).state);
        in = ready(); in.quiet = true; assertEquals("quiet", ProactiveStatus.evaluate(in).state);
        in = ready(); in.focused = true; assertEquals("focus", ProactiveStatus.evaluate(in).state);
        in = ready(); in.sleeping = true; assertEquals("sleep", ProactiveStatus.evaluate(in).state);
        in = ready(); in.busy = true; assertEquals("busy", ProactiveStatus.evaluate(in).state);
        in = ready(); in.chatOpen = true; assertEquals("chat", ProactiveStatus.evaluate(in).state);
        in = ready(); in.watching = true; in.casual = false; assertEquals("frame", ProactiveStatus.evaluate(in).state);
        in = ready(); in.casual = false; assertEquals("unchanged", ProactiveStatus.evaluate(in).state);
        in = ready(); in.waitingReply = true; assertEquals("reply", ProactiveStatus.evaluate(in).state);
        assertEquals(0, ProactiveStatus.evaluate(in).nextAt);
        in = ready(); in.hasTopic = false; assertEquals("topic", ProactiveStatus.evaluate(in).state);
    }
    @Test public void aNewScreenCanStillBeAnalyzedAfterIdleChatPauses() {
        ProactiveStatus.Input in = ready(); in.waitingReply = true;
        in.watching = in.frameReady = in.changed = true;
        assertEquals("waiting", ProactiveStatus.evaluate(in).state);
    }
    @Test public void inspectingDeadlinesDoesNotResetTheScheduler() {
        ProactivePolicy policy = new ProactivePolicy(); policy.attempted(1000);
        for (int i = 1001; i < 2000; i++) assertEquals(2000, policy.nextAt(i, 1));
        assertTrue(policy.eligible(2000, 12, 1, true, true, false, true, false, false, false));
        ConversationTopics topics = new ConversationTopics("{}", 1000);
        assertEquals(2000, topics.nextAt(1500, 1)); assertTrue(topics.eligible(2000, 1));
    }
    @Test public void legacyMemoriesGainCategoriesWithoutLosingIdsOrText() {
        MemoryBook book = new MemoryBook(JsonData.object("items", new JSONArray()
            .put(JsonData.object("id", "a", "text", "叫我小林"))
            .put(JsonData.object("id", "b", "text", "我喜欢科幻", "category", "future-category"))
            .put(JsonData.object("id", "c", "text", "计划学习画画"))).toString());
        assertEquals(3, book.available().length());
        assertEquals("name", book.available().optJSONObject(0).optString("category"));
        assertEquals("preference", book.available().optJSONObject(1).optString("category"));
        assertEquals("plan", book.available().optJSONObject(2).optString("category"));
        assertEquals("c", book.available().optJSONObject(2).optString("id"));
    }
    @Test public void completedPlansRemainRecallableButAreExcludedFromProactiveTopics() {
        MemoryBook book = new MemoryBook("{}"); String id = book.save("", "学习画画", "plan", "manual", 1);
        book.complete(id, true, 2); assertEquals(0, book.available().length()); assertTrue(book.context().contains("completed"));
        MemoryBook restored = new MemoryBook(book.serialize());
        ConversationTopics topics = new ConversationTopics("{}", 3);
        assertFalse(topics.choose(new JSONArray(), restored.snapshot().optJSONArray("items"), 3).key.startsWith("memory:"));
        restored.save(id, "学习画画的计划已完成", "plan", "manual", 4);
        assertEquals(0, restored.available().length()); restored.complete(id, false, 5); assertEquals(1, restored.available().length());
    }
    @Test public void aCompletionDuringAnAiTurnCannotBeOverwrittenByThatTurn() throws Exception {
        MemoryBook book = new MemoryBook("{}"); String id = book.save("", "计划学画画", "plan", "manual", 1); long rev = book.revision();
        book.complete(id, true, 2);
        AiTurn turn = AiTurn.parse(JsonData.object("reply", "好的", "memories", new JSONArray().put(JsonData.object("id", id, "text", "仍在学画画", "category", "plan", "evidence", "计划学画画"))).toString(), true);
        book.learn(turn, "计划学画画", rev, 3); assertEquals(0, book.available().length()); assertFalse(book.context().contains("仍在"));
    }
    @Test public void mergingPreservesTargetIdentityCategoryAndStatusInBothOrderings() {
        for (boolean reverse : new boolean[]{false, true}) {
            MemoryBook book = new MemoryBook("{}"); String first = book.save("", "学习画画", "plan", "manual", 1);
            String second = book.save("", "每周练习", "plan", "manual", 2);
            String target = reverse ? second : first, other = reverse ? first : second;
            book.complete(target, true, 3); book.merge(target, other, "学习画画，每周练习（已完成）", 4);
            JSONObject saved = new MemoryBook(book.serialize()).snapshot().optJSONArray("items").optJSONObject(0);
            assertEquals(target, saved.optString("id")); assertEquals("plan", saved.optString("category")); assertTrue(saved.optBoolean("completed"));
            assertEquals(1, book.snapshot().optJSONArray("items").length());
        }
    }
    @Test public void automaticReclassificationCannotReactivateACompletedPlan() throws Exception {
        MemoryBook book = new MemoryBook("{}"); String id = book.save("", "学画画", "plan", "manual", 1);
        book.complete(id, true, 2);
        AiTurn turn = AiTurn.parse(JsonData.object("reply", "好的", "memories", new JSONArray().put(JsonData.object("id", id, "text", "喜欢画画", "category", "preference", "evidence", "喜欢画画"))).toString(), true);
        book.learn(turn, "喜欢画画", book.revision(), 3);
        assertEquals(0, book.available().length()); assertTrue(book.context().contains("completed"));
        assertEquals("plan", book.snapshot().optJSONArray("items").optJSONObject(0).optString("category"));
    }
    @Test public void invalidMergesNeverDeleteOrChangeTheOriginalMemories() {
        MemoryBook book = new MemoryBook("{}"); String first = book.save("", "甲", "manual", 1), second = book.save("", "乙", "manual", 2);
        String before = book.serialize();
        for (String[] change : new String[][]{{first, first, "合并"}, {first, "missing", "合并"}, {first, second, "长".repeat(161)}, {first, second, " "}}) {
            try { book.merge(change[0], change[1], change[2], 3); fail(); } catch (IllegalArgumentException expected) { }
            assertEquals(before, book.serialize());
        }
    }
    @Test public void longBubblePagesPreserveEveryCharacterIncludingEmojiAndNewlines() {
        for (String text : new String[]{"你好😀。".repeat(80), "abcdefghijk".repeat(20), "\n".repeat(100), "短句。下一句！\n".repeat(30)}) {
            List<String> pages = BubblePages.split(text, 100); assertEquals(text, String.join("", pages));
            for (String page : pages) {
                assertTrue(page.codePointCount(0, page.length()) <= 100);
                assertFalse(Character.isLowSurrogate(page.charAt(0))); assertFalse(Character.isHighSurrogate(page.charAt(page.length() - 1)));
                assertTrue(page.chars().filter(c -> c == '\n').count() <= 4);
            }
        }
    }
    @Test public void bubbleDurationRejectsValuesOutsideOneToThreeHundredSeconds() {
        assertEquals(1, BubblePages.requireSeconds(1)); assertEquals(300, BubblePages.requireSeconds(300));
        for (int value : new int[]{0, -1, 301, Integer.MAX_VALUE}) { try { BubblePages.requireSeconds(value); fail(); } catch (IllegalArgumentException expected) { } }
    }
    @Test public void retainedSharingBacksOffWhileManualRequestsAndWatchModeRemainImmediate() {
        CaptureCadence cadence = new CaptureCadence(); assertTrue(cadence.due(0));
        cadence.processed(0, true); assertEquals(8000, cadence.intervalMs());assertFalse(cadence.due(7999));
        cadence.processed(8000, false); assertEquals(15000, cadence.intervalMs());
        assertEquals(1, cadence.delayMs(22999));assertTrue(cadence.due(23000));
        cadence.processed(23000, false);cadence.processed(38000, false);assertEquals(30000,cadence.intervalMs());
        cadence.processed(68000,true);assertEquals(8000,cadence.intervalMs());
        cadence.together(true);assertTrue(cadence.due(68001));assertEquals(1000,cadence.intervalMs());
        cadence.together(false);assertEquals(8000,cadence.intervalMs());
        cadence.reset();assertTrue(cadence.due(68002));assertEquals(0,cadence.delayMs(68002));
    }
    @Test public void newsSurvivesUnansweredIdleChatButHonorsLockAndNight(){ProactiveStatus.Input in=ready();in.news=true;in.newsAt=20000;in.waitingReply=true;assertEquals(20000,ProactiveStatus.evaluate(in).nextAt);in.casual=false;in.watching=true;in.frameReady=false;assertEquals(20000,ProactiveStatus.evaluate(in).nextAt);in.now=20000;assertEquals("ready",ProactiveStatus.evaluate(in).state);in.unlocked=false;assertEquals("locked",ProactiveStatus.evaluate(in).state);in.unlocked=true;in.hour=23;assertEquals("night",ProactiveStatus.evaluate(in).state);}
    @Test public void bubblePagesKeepClosingQuotesAndFallbackToClauses() {
        String quoted = "字".repeat(48) + "他说：“没关系。”" + "字".repeat(60);
        List<String> pages = BubblePages.split(quoted, 100);
        assertEquals(quoted, String.join("", pages));
        assertTrue(pages.get(0).endsWith("。”"));
        String clauseOnly = "字".repeat(55) + "，" + "字".repeat(65);
        List<String> clausePages = BubblePages.split(clauseOnly, 100);
        assertEquals(clauseOnly, String.join("", clausePages));
        assertTrue(clausePages.get(0).endsWith("，"));
    }
}
