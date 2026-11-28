package com.requiem.pet;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReplyVarietyTest {
    private JSONArray history(String role, String content) throws Exception {
        return new JSONArray().put(new JSONObject().put("role", role).put("content", content));
    }
    @Test public void proactiveRepeatsAreSkippedDespitePunctuationAndSpacing() throws Exception {
        assertFalse(ReplyVariety.shouldSpeak("嗯，我在这里！", history("assistant", "嗯，我在这里。"), true));
        assertFalse(ReplyVariety.shouldSpeak("我 在 这里", history("assistant", "我在这里。"), true));
        assertTrue(ReplyVariety.shouldSpeak("我在这里。", history("user", "我在这里。"), true));
    }
    @Test public void answeringUsersAndNewFactsAreNotSilenced() throws Exception {
        assertTrue(ReplyVariety.shouldSpeak("嗯，我在这里。", history("assistant", "嗯，我在这里。"), false));
        assertTrue(ReplyVariety.shouldSpeak("还剩21分钟", history("assistant", "还剩22分钟"), true));
        assertTrue(ReplyVariety.shouldSpeak("🙂", history("assistant", "😋"), true));
    }
    @Test public void silenceIsHonoredAndOnlyRecentAssistantRepliesAreCompared() throws Exception {
        assertFalse(ReplyVariety.shouldSpeak(" [SILENT] ", new JSONArray(), true));
        assertFalse(ReplyVariety.shouldSpeak(" ", new JSONArray(), false));
        JSONArray history = history("assistant", "很久以前说过的话");
        for (int i = 0; i < 20; i++) history.put(new JSONObject().put("role", "assistant").put("content", "新消息" + i));
        assertTrue(ReplyVariety.shouldSpeak("很久以前说过的话", history, true));
        assertFalse(ReplyVariety.shouldSpeak("新消息0", history, true));
    }
    @Test public void aRecentlyUsedGreetingStaysBlockedBeyondTheOldEightReplyWindow()throws Exception{
        JSONArray rows=history("assistant","今天也一起慢慢来吧。");
        for(int i=0;i<12;i++)rows.put(new JSONObject().put("role","assistant").put("content","另一件小事"+i));
        assertFalse(ReplyVariety.shouldSpeak("今天也一起慢慢来吧！",rows,true));
        assertTrue(ReplyVariety.shouldSpeak("今天也一起慢慢来吧！",rows,false));
    }
    @Test public void smallRewordingsAreSuppressedOnlyForProactiveReplies() throws Exception {
        String before = "今天也一起慢慢来吧。我就在这里，陪你把手边的小事一点点做完。";
        String after = "今天也一起慢慢来吧，我就在这里，陪你把手边的小事慢慢做完。";
        assertFalse(ReplyVariety.shouldSpeak(after, history("assistant", before), true));
        assertTrue(ReplyVariety.shouldSpeak(after, history("assistant", before), false));
        assertTrue(ReplyVariety.shouldSpeak("故事里的伏笔有时藏在人物第一次出场的动作里，回头再看会觉得很有趣。", history("assistant", before), true));
    }
    @Test public void changedNumbersInDetailedRepliesRemainVisible() throws Exception {
        assertTrue(ReplyVariety.shouldSpeak("这个计划可以分成3步，先处理最容易的一步，再去处理后面的部分。",
            history("assistant", "这个计划可以分成2步，先处理最容易的一步，再去处理后面的部分。"), true));
    }
}
