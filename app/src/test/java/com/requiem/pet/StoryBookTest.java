package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class StoryBookTest {
    final long now=100000000L;
    StoryBook book(){StoryBook b=new StoryBook("{}");b.save(JsonData.object("expectedRevision",1,"seed","你是离开故乡寻找姐姐的小雅，世界中没有魔法。","current","刚到港口，尚未找到姐姐。","enabled",true,"intervalHours",24),now);return b;}
    JSONObject chapter(String content){return JsonData.object("advance",true,"title","港口来信","content",content,"summary","小雅抵达港口，收到一封未署名的来信，姐姐下落仍不明。","current","准备辨认来信上的旧印章。");}
    @Test public void noSeedNeverSchedulesEvenManualAndConfiguredStoryDefaultsToDaily(){StoryBook empty=new StoryBook("{}");assertFalse(empty.due(now,true));StoryBook b=book();assertEquals(24,b.root.optInt("intervalHours"));assertFalse(b.due(now,false));assertTrue(b.due(now+24*StoryBook.HOUR,false));assertTrue(b.due(now,true));}
    @Test public void chapterPreservesLockedSeedAndUpdatesOnlyFictionLedger(){StoryBook b=book();String seed=b.root.optString("seed");JSONObject result=b.apply(chapter("小雅在码头收到来信。"),now+1,false);assertEquals(seed,b.root.optString("seed"));assertEquals(1,result.optLong("id"));assertEquals(now+1,b.root.optLong("lastAt"));assertEquals("准备辨认来信上的旧印章。",b.root.optString("current"));}
    @Test public void invalidResultCannotPartiallyWrite(){StoryBook b=book();String before=b.serialize();try{b.apply(JsonData.object("advance",true,"title","坏章节","content","内容","summary","","current","错误更新"),now,false);fail();}catch(IllegalArgumentException expected){}assertEquals(before,b.serialize());}
    @Test public void skipsAndDuplicateResultsDoNotCreateChapters(){StoryBook b=book();assertNull(b.apply(JsonData.object("advance",false,"reason","暂时没有合适的新进展"),now+1,false));assertEquals(0,b.root.optLong("sequence"));assertNull(b.apply(chapter("重复内容"),now+2,true));assertEquals(0,b.root.optLong("sequence"));assertEquals(0,b.root.optLong("lastAt"));}
    @Test public void overduePeriodsCoalesceAndFailureRetainsCurrentStory(){StoryBook b=book();long muchLater=now+30*24*StoryBook.HOUR;assertTrue(b.due(muchLater,false));b.apply(chapter("新的进展"),muchLater,false);assertEquals(muchLater+24*StoryBook.HOUR,b.root.optLong("nextAt"));String current=b.root.optString("current");b.failure(muchLater+1);assertEquals(current,b.root.optString("current"));assertEquals(1,b.root.optLong("sequence"));assertEquals(muchLater+1+5*60000,b.root.optLong("nextAt"));b.failure(muchLater+2);assertEquals(muchLater+2+10*60000,b.root.optLong("nextAt"));}
    @Test public void pauseStopsAutomaticWritingButAllowsManualAndRejectsStaleSettings(){StoryBook b=book();long revision=b.revision();b.save(JsonData.object("expectedRevision",revision,"seed",b.root.optString("seed"),"current","用户修订后的当前剧情","enabled",false,"intervalHours",6),now);assertFalse(b.due(now+100*StoryBook.HOUR,false));assertTrue(b.due(now,true));try{b.save(JsonData.object("expectedRevision",revision,"seed","覆盖","current","","enabled",true,"intervalHours",24),now);fail();}catch(IllegalArgumentException expected){}assertEquals("用户修订后的当前剧情",b.root.optString("current"));}
    @Test public void recentContextIsBoundedWhileSequenceAndSummaryPersist(){StoryBook b=book();for(int i=0;i<8;i++)b.apply(chapter("章节"+i),now+i,false);b=new StoryBook(b.serialize());assertEquals(8,b.root.optLong("sequence"));assertEquals(3,b.root.optJSONArray("recent").length());assertTrue(b.context().contains("角色虚构故事"));assertTrue(b.context("你好").length()<400);assertTrue(b.context("你的故事发展到哪里了").contains("底稿："));assertTrue(b.input("角色人设").toString().contains("姐姐下落仍不明"));}
    @Test public void explicitFictionMessagesCannotBecomeUserFactsOrPersonaEvidence()throws Exception{
        String text="你的故事里我去港口寻找姐姐，继续写下一章";assertTrue(StoryBook.storyPrompt(text));
        MemoryBook memory=new MemoryBook("{}");AiTurn turn=AiTurn.parse(JsonData.object("reply","继续故事","memories",new JSONArray().put(JsonData.object("text","用户在港口寻找姐姐","category","plan","evidence","我去港口寻找姐姐"))).toString(),true);
        memory.learn(turn,text,memory.revision(),now);assertEquals(0,memory.available().length());
        JSONArray batch=MemoryReview.prepare(new JSONArray().put(JsonData.object("id",1,"sync_id","user-1","role","user","category","chat","time",now,"content",text)));
        assertFalse(batch.optJSONObject(0).optBoolean("can_learn_user_fact"));assertEquals(0,PersonaBook.sources(memory,batch).length());
    }
    @Test public void queuedManualWorkSurvivesRestartAndCanBeCancelledWhileAutomaticIsPaused(){
        StoryBook b=book();b.save(JsonData.object("expectedRevision",b.revision(),"seed",b.root.optString("seed"),"current",b.root.optString("current"),"enabled",false,"intervalHours",24),now);
        assertFalse(b.active());b.queue();b=new StoryBook(b.serialize());assertTrue(b.active());assertTrue(b.due(now,false));assertTrue(b.root.optBoolean("queued"));
        b.cancelQueued();assertFalse(b.active());assertFalse(b.due(now,false));
        b.queue();b.reserve(now);assertFalse(b.root.optBoolean("queued"));assertTrue(b.root.optBoolean("inFlight"));b.failure(now+1);assertFalse(b.root.optBoolean("inFlight"));assertFalse(b.due(now+100*StoryBook.HOUR,false));assertTrue(b.root.optString("status").contains("手动重试"));
    }
    @Test public void changingCurrentPlotDoesNotPushBackTheScheduledWriteAndNoOpSaveKeepsRevision(){
        StoryBook b=book();long next=b.root.optLong("nextAt"),revision=b.revision();
        JSONObject same=JsonData.object("expectedRevision",revision,"seed",b.root.optString("seed"),"current",b.root.optString("current"),"enabled",true,"intervalHours",24);
        b.save(same,now+StoryBook.HOUR);assertEquals(next,b.root.optLong("nextAt"));assertEquals(revision,b.revision());
        AutomationState.put(same,"current","用户更新了剧情线索");b.save(same,now+2*StoryBook.HOUR);assertEquals(next,b.root.optLong("nextAt"));assertEquals(revision+1,b.revision());
    }
    @Test public void clearingSeedRetainsHistoryButStopsAllChatContextAndAutomaticCalls(){
        StoryBook b=book();b.apply(chapter("仍然保留的旧章节"),now,false);
        b.save(JsonData.object("expectedRevision",b.revision(),"seed","","current",b.root.optString("current"),"enabled",true,"intervalHours",24),now+1);
        assertEquals("",b.context());assertEquals("",b.context("你好"));assertEquals("",b.context("你的故事"));assertFalse(b.active());assertFalse(b.due(now+100*StoryBook.HOUR,true));assertEquals(1,b.root.optLong("sequence"));assertEquals(1,b.root.optJSONArray("recent").length());
    }
    @Test public void explicitSearchStillWorksAndReadingPlansAreNotMistakenForRoleFiction(){
        assertFalse(StoryBook.searchAllowed("你的故事发展到哪里了"));assertTrue(StoryBook.searchAllowed("搜索角色故事里提到的真实港口"));assertFalse(StoryBook.storyPrompt("我明天准备阅读下一章"));assertTrue(StoryBook.storyPrompt("继续写下一章"));
    }
    @Test public void cutSentenceAndNoteTextKeepCleanChineseBoundaries(){
        String text="港口起了薄雾。小雅把信折好放进口袋里，顺手拉紧了外套领口。远处的灯塔慢慢亮了起来。";
        String cut=StoryBook.cutSentence(text,30);
        assertTrue(cut.endsWith("。")||cut.endsWith("，"));
        assertTrue(cut.length()<=30);
        StoryBook b=book();
        b.apply(chapter("港口起了薄雾，小雅站在石阶边等船。"),now+1,false);
        String note=b.noteText(b.root.optJSONArray("recent"));
        assertTrue(note.contains("角色故事（自动置顶）"));
        assertTrue(note.contains("第1章 · 港口来信"));
    }
    @Test public void upsertPinnedNoteReusesIdAndStaysPinned(){
        TaskBook tb=new TaskBook("[]","dev-1");
        tb.upsertPinnedNote(StoryBook.PINNED_NOTE_ID,"第一版故事","角色故事","角色故事",now);
        tb.upsertPinnedNote(StoryBook.PINNED_NOTE_ID,"第二版故事","角色故事","角色故事",now+1);
        assertEquals(1,tb.items().length());
        JSONObject row=tb.find(StoryBook.PINNED_NOTE_ID);
        assertNotNull(row);
        assertTrue(row.optBoolean("pinned"));
        assertEquals("第二版故事",row.optString("text"));
    }
    @Test public void resetClearsChaptersStateAndOptionallyKeepsSeed(){
        StoryBook b=book();
        b.apply(chapter("第一章正文内容。"),now+1,false);
        long rev=b.revision();
        b.reset(true,now+2);
        assertEquals(0L,b.root.optLong("sequence"));
        assertEquals("",b.root.optString("current"));
        assertEquals("",b.root.optString("summary"));
        assertFalse(b.root.optString("seed").isEmpty());
        assertEquals(rev+1,b.revision());
        b.reset(false,now+3);
        assertEquals("",b.root.optString("seed"));
    }
    @Test public void parseMarkdownManuscriptReadsSeedCurrentAndChapters(){
        String md="# 角色故事（虚构）\n\n## 故事底稿\n\n住在海边小镇的角色。\n\n## 当前剧情\n\n刚收到一封旧信。\n\n## 第1章 · 港口来信\n\n2026-12-22 10:30\n\n清晨有雾。\n\n## 第2章 · 旧码头\n\n风把木牌吹响了。";
        JSONObject parsed=StoryBook.parseMarkdownManuscript(md,now);
        assertEquals("住在海边小镇的角色。",parsed.optString("seed"));
        assertEquals("刚收到一封旧信。",parsed.optString("current"));
        JSONArray ch=parsed.optJSONArray("chapters");
        assertEquals(2,ch.length());
        assertEquals(1L,ch.optJSONObject(0).optLong("id"));
        assertEquals("港口来信",ch.optJSONObject(0).optString("title"));
        assertEquals("清晨有雾。",ch.optJSONObject(0).optString("content"));
        assertEquals(2L,ch.optJSONObject(1).optLong("id"));
        assertEquals("旧码头",ch.optJSONObject(1).optString("title"));
        assertEquals("风把木牌吹响了。",ch.optJSONObject(1).optString("content"));
    }
}
