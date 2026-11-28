package com.requiem.pet;

import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;

public class MemoryBookTest {
    private AiTurn turn(String text, String quote, String id) throws Exception {
        return AiTurn.parse(JsonData.object("reply", "收到", "memories", new JSONArray().put(JsonData.object("text", text, "evidence", quote, "id", id))).toString(), true);
    }
    @Test public void manualEditsPersistAndDoNotDuplicateEquivalentFacts() {
        MemoryBook book = new MemoryBook("{}");
        String id = book.save("", "我喜欢科幻小说。", "manual", 1);
        assertEquals(id, book.save("", "我喜欢科幻小说", "manual", 2));
        assertEquals(1, book.available().length());
        book.save(id, "我现在喜欢推理小说", "manual", 3);
        MemoryBook restored = new MemoryBook(book.serialize());
        assertEquals("我现在喜欢推理小说", restored.available().optJSONObject(0).optString("text"));
        restored.delete(id); assertEquals(0, restored.available().length());
    }
    @Test public void clearAndDisableProtectContextButAllowManagingSavedEntries() {
        MemoryBook book = new MemoryBook("{}"); book.save("", "称呼我小林", "manual", 1);
        book.configure(false, true);
        assertFalse(book.automatic()); assertEquals("", book.context()); assertEquals(0, book.available().length());
        assertEquals(1, book.snapshot().optJSONArray("items").length());
        MemoryBook restored = new MemoryBook(book.serialize());
        assertFalse(restored.enabled()); restored.configure(true, false);
        assertFalse(restored.automatic()); assertTrue(restored.context().contains("小林"));
        restored.clear(); assertEquals("", restored.context());
    }
    @Test public void limitsRejectLongFactsAndPreserveExistingEntriesAtCapacity() {
        MemoryBook book = new MemoryBook("{}");
        for (int i = 0; i < MemoryBook.LIMIT; i++) book.save("", "偏好" + i, "manual", i);
        try { book.save("", "额外一条", "manual", 40); fail(); } catch (IllegalArgumentException expected) { }
        String id = book.available().optJSONObject(0).optString("id");
        book.save(id, "更新已有记忆", "manual", 41); assertEquals(MemoryBook.LIMIT, book.available().length());
        try { book.save(id, "长".repeat(161), "manual", 42); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals("更新已有记忆", book.available().optJSONObject(0).optString("text"));
    }
    @Test public void learningRequiresLiteralEvidenceFromTheCurrentUserMessage() throws Exception {
        MemoryBook book = new MemoryBook("{}");
        book.learn(turn("用户喜欢科幻小说", "我喜欢科幻小说", ""), "我喜欢科幻小说", book.revision(), 1);
        assertEquals(1, book.available().length());
        book.learn(turn("用户喜欢咖啡", "我喜欢咖啡", ""), "今天聊电影", book.revision(), 2);
        assertEquals(1, book.available().length());
        String id = book.available().optJSONObject(0).optString("id");
        book.learn(turn("用户现在喜欢推理小说", "我现在喜欢推理小说", id), "我现在喜欢推理小说", book.revision(), 3);
        assertEquals("用户现在喜欢推理小说", book.available().optJSONObject(0).optString("text"));
    }
    @Test public void deletedOrEditedMemoryCannotBeRestoredByAStaleRequest() throws Exception {
        MemoryBook book = new MemoryBook("{}"); String id = book.save("", "旧喜好", "manual", 1);
        long pendingRevision = book.revision(); book.delete(id);
        book.learn(turn("用户喜欢旧喜好", "我喜欢旧喜好", ""), "我喜欢旧喜好", pendingRevision, 2);
        assertEquals(0, book.available().length());
        String newId = book.save("", "新喜好", "manual", 3);
        pendingRevision = book.revision(); book.save(newId, "手动修正", "manual", 4);
        book.learn(turn("覆盖成旧喜好", "我喜欢旧喜好", newId), "我喜欢旧喜好", pendingRevision, 5);
        assertEquals("手动修正", book.available().optJSONObject(0).optString("text"));
    }
    @Test public void disabledAutoSensitiveDataAndQuestionsAreNotLearned() throws Exception {
        MemoryBook book = new MemoryBook("{}");
        book.learn(turn("用户密码是123", "我的密码是123", ""), "我的密码是123", book.revision(), 1);
        book.learn(turn("用户喜欢咖啡", "我是不是喜欢咖啡", ""), "我是不是喜欢咖啡？", book.revision(), 2);
        AiTurn malformed = AiTurn.parse(JsonData.object("reply", "收到", "memories", new JSONArray().put(
            JsonData.object("text", new JSONArray().put("不是文本"), "evidence", "我喜欢咖啡"))).toString(), true);
        book.learn(malformed, "我喜欢咖啡", book.revision(), 3);
        assertEquals(0, book.available().length());
        book.configure(true, false);
        book.learn(turn("用户喜欢咖啡", "我喜欢咖啡", ""), "我喜欢咖啡", book.revision(), 3);
        assertEquals(0, book.available().length());
    }
    @Test public void forgettingRequiresAnExplicitCurrentRequest() throws Exception {
        MemoryBook book = new MemoryBook("{}"); String id = book.save("", "用户喜欢咖啡", "manual", 1);
        AiTurn request = AiTurn.parse(JsonData.object("reply", "好的", "forget", new JSONArray().put(JsonData.object("id", id, "evidence", "聊聊咖啡"))).toString(), true);
        book.learn(request, "聊聊咖啡", book.revision(), 2); assertEquals(1, book.available().length());
        request = AiTurn.parse(JsonData.object("reply", "好的", "forget", new JSONArray().put(JsonData.object("id", id, "evidence", "忘记我喜欢咖啡"))).toString(), true);
        book.learn(request, "忘记我喜欢咖啡", book.revision(), 3); assertEquals(0, book.available().length());
    }
    @Test public void invalidSavedDataAndUnknownUpdateIdsCannotCreateGhostEntries() {
        MemoryBook book = new MemoryBook("broken-json"); assertEquals(0, book.available().length());
        try { book.save("missing-id", "不能复活", "manual", 1); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(0, book.available().length());
    }
    @Test public void documentPersistsAlongsideExistingFactsAndRejectsStaleEdits() {
        MemoryBook old=new MemoryBook("{}");
        String id=old.save("","我喜欢纪录片","manual",1);
        old.saveDocument("# 长期计划\n\n秋天去山里徒步。",0);
        old.save(id,"我喜欢自然纪录片","manual",2);
        old.saveDocument("# 长期计划\n\n秋天去贵州徒步。",1);
        MemoryBook restored=new MemoryBook(old.serialize());
        assertEquals("# 长期计划\n\n秋天去贵州徒步。",restored.snapshot().optString("document"));
        assertEquals(id,restored.available().optJSONObject(0).optString("id"));
        assertThrows(IllegalArgumentException.class,()->restored.saveDocument("旧草稿",1));
        assertTrue(restored.documentContext("贵州徒步").contains("贵州徒步"));
        restored.configure(false,true);
        assertEquals("",restored.documentContext("贵州徒步"));
    }

    @Test public void longDocumentContextFindsRelevantTextNearTheEndAndStaysBounded() {
        MemoryBook book=new MemoryBook("{}");
        book.saveDocument(("日常记录"+"甲".repeat(650)+"\n").repeat(10)+"我的摄影设备是富士相机。",0);
        String context=book.documentContext("我的富士相机是什么");
        assertTrue(context.contains("富士相机"));
        assertTrue(context.length()<2500);
    }
    @Test public void cloudPinTextsKeepCurrentEntriesWithoutExposingMutableState() {
        MemoryBook book = new MemoryBook("{}");
        String id = book.save("", "喜欢科幻小说", "manual", 1);
        book.save(id, "喜欢推理小说", "manual", 2);
        book.save("", "回答简短", "manual", 3);
        JSONArray pins = book.pinTexts();
        assertEquals(2, pins.length());
        assertEquals("喜欢推理小说", pins.optString(0));
        assertEquals("回答简短", pins.optString(1));
        try { pins.put(0, "意外修改"); } catch (JSONException e) { throw new AssertionError(e); }
        assertEquals("喜欢推理小说", book.pinTexts().optString(0));
        book.delete(id);
        assertEquals(1, book.pinTexts().length());
        assertEquals("回答简短", book.pinTexts().optString(0));
    }
}
