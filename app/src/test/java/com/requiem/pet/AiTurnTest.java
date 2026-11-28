package com.requiem.pet;

import org.junit.Test;
import org.json.*;
import java.io.IOException;
import static org.junit.Assert.*;

public class AiTurnTest {
    @Test public void structuredReplyKeepsMemoryMetadataOutOfChat() throws Exception {
        String content = JsonData.object("reply", "小林，今天想聊什么？", "memories", new JSONArray().put(JsonData.object("text", "称呼用户小林", "evidence", "叫我小林"))).toString();
        AiTurn result = AiTurn.parse(content, true);
        assertEquals("小林，今天想聊什么？", result.reply); assertEquals(1, result.memories.length());
        assertFalse(result.reply.contains("evidence"));
        assertEquals(result.reply, AiTurn.parse("```json\n" + content + "\n```", true).reply);
        assertEquals(result.reply, AiTurn.parse("```JSON\n" + content + "\n```", true).reply);
    }
    @Test public void textFallbackAndDisabledMemoryDoNotCreateFacts() throws Exception {
        AiTurn fallback = AiTurn.parse("没有结构化格式的正常回答", true);
        assertEquals("没有结构化格式的正常回答", fallback.reply); assertEquals(0, fallback.memories.length());
        String json = "{\"reply\":\"按用户要求输出的JSON\"}";
        assertEquals(json, AiTurn.parse(json, false).reply);
        assertEquals("[SILENT]", AiTurn.parse("[SILENT]", false).reply);
    }
    @Test public void incompleteEnvelopeProducesRetryableErrorInsteadOfLeakingMetadata() {
        for (String content : new String[]{"{\"reply\":\"中断", "{\"memories\":[]}", "{\"reply\":null}", "{\"reply\":\"\"}"}) {
            try { AiTurn.parse(content, true); fail(content); } catch (IOException expected) { }
        }
    }
    @Test public void fullReplyIsPreservedForScrollableDisplay() throws Exception {
        AiTurn turn = AiTurn.parse(JsonData.object("reply", "长".repeat(2200), "memories", new JSONArray().put(JsonData.object("text", "用户喜欢小说"))).toString(), true);
        assertEquals(2200, turn.reply.length()); assertEquals(1, turn.memories.length());
    }
}
