package com.requiem.pet;

import org.json.*;
import org.junit.Test;
import java.time.*;
import static org.junit.Assert.*;

public class AutomationStateTest {
    private static final long NOW=Instant.parse("2026-11-25T01:00:00Z").toEpochMilli();
    private AutomationState enabled(){
        AutomationState s=new AutomationState("{}");
        s.configure(JsonData.object("search",true,"notify",true,"briefing",true,"zone","Asia/Shanghai","quietStart",23,"quietEnd",8));
        return s;
    }
    private String event(AutomationState s){return s.addEvent(JsonData.object("title","公开软件发布","query","公开软件 官方 发布 公告","kind","product","priority",1),NOW);}
    private JSONArray sources(){
        return new JSONArray().put(JsonData.object("title","正式发布","url","https://example.com/news","text","官方宣布今天正式发布新版本，新增离线模式。"))
            .put(JsonData.object("title","确认发布","url","https://example.org/report","text","官方宣布今天正式发布新版本，新增离线模式。"));
    }
    private JSONObject change(){return JsonData.object("changed",true,"summary","发布新版本，新增离线模式","factKey","release-2.0",
        "verified",true,"eventAt","2026-11-25","publishedAt","2026-11-25","evidence","官方宣布今天正式发布新版本","sourceUrl","https://example.com/news");}
    @Test public void relativeDatesCrossYearAndRespectTimeZone()throws Exception{
        long t=Instant.parse("2026-01-01T00:30:00Z").toEpochMilli();
        assertEquals("2025-12-31",MemoryTime.range("昨天",t,"Asia/Shanghai").getString("start"));
        assertEquals("2025-12-30",MemoryTime.range("前天",t,"Asia/Shanghai").getString("start"));
        assertEquals("2025-12-01",MemoryTime.range("上个月",t,"Asia/Shanghai").getString("start"));
        assertEquals("2025-12-22",MemoryTime.range("上周",t,"Asia/Shanghai").getString("start"));
        assertEquals("2025-12-31",MemoryTime.day(t,"America/Los_Angeles"));
    }
    @Test public void invalidTimezoneIsRejectedWithoutChangingConfiguration(){
        AutomationState s=enabled();String before=s.serialize();
        try{s.configure(JsonData.object("zone","Invalid/Zone"));fail();}catch(Exception expected){}
        assertEquals(before,s.serialize());
    }
    @Test public void midnightCreatesOneDayAndRestartCatchesUpOnce(){
        AutomationState s=enabled();s.calendar(NOW);int count=s.days().length();
        s.calendar(NOW);assertEquals(count,s.days().length());
        s=new AutomationState(s.serialize());s.calendar(NOW+3*24*AutomationState.HOUR);
        JSONObject old=s.days().optJSONObject("2026-11-25");
        assertEquals("summarized",old.optString("status"));long summarized=old.optLong("summarizedAt");
        s.calendar(NOW+3*24*AutomationState.HOUR+1000);
        assertEquals(summarized,old.optLong("summarizedAt"));
    }
    @Test public void noAuthorizationMeansNoSearchAndDeletionCannotAutoResurrect(){
        AutomationState s=enabled();s.candidate("科技发布新闻",NOW);
        assertTrue(s.due(NOW).isEmpty());
        String id=s.events().keys().next();s.eventAction(id,"delete",NOW);
        s.candidate("科技发布新闻",NOW+1000);assertEquals(0,s.events().length());
    }
    @Test public void privateQueriesAreRejected(){
        AutomationState s=enabled();
        try{s.addEvent(JsonData.object("title","查询","query","我的订单 12345"),NOW);fail();}catch(IllegalArgumentException expected){}
        assertEquals(0,s.events().length());
    }
    @Test public void ordinaryPeriodIsTwentyFourHoursAndChangesCanAccelerate(){
        AutomationState s=enabled();String id=event(s);JSONObject row=s.events().optJSONObject(id);
        assertEquals(24*AutomationState.HOUR,s.period(row));
        JSONObject c=change();AutomationState.put(c,"major",true);s.checked(id,sources(),c,NOW);
        assertEquals(12*AutomationState.HOUR,s.period(row));
    }
    @Test public void threeUnchangedChecksLowerFrequencyAndDormancyStopsQueries(){
        AutomationState s=enabled();String id=event(s);
        for(int i=0;i<3;i++)s.checked(id,sources(),null,NOW+i);
        assertEquals(48*AutomationState.HOUR,s.period(s.events().optJSONObject(id)));
        for(int i=3;i<12;i++)s.checked(id,sources(),null,NOW+i);
        assertEquals("dormant",s.events().optJSONObject(id).optString("status"));
        assertTrue(s.due(NOW+100*24*AutomationState.HOUR).isEmpty());
    }
    @Test public void restartCoalescesOverdueQueriesAndSortsPriority(){
        AutomationState s=enabled();String low=event(s);
        String high=s.addEvent(JsonData.object("title","紧急公开事件","query","公开事件 官方进展","kind","breaking","priority",0),NOW);
        s=new AutomationState(s.serialize());
        assertEquals(2,s.due(NOW+7*24*AutomationState.HOUR).size());
        assertEquals(high,s.due(NOW+7*24*AutomationState.HOUR).get(0).optString("id"));
        assertEquals(low,s.due(NOW+7*24*AutomationState.HOUR).get(1).optString("id"));
    }
    @Test public void oldCapsCannotBlockUsageAndStatisticsSurviveRestart(){
        AutomationState s=enabled();
        AutomationState.put(s.config(),"maxQueries",1);AutomationState.put(s.config(),"maxModels",1);
        AutomationState.put(s.config(),"maxTokens",100);
        s.recordUsage(20,30,200000,NOW);
        s=new AutomationState(s.serialize());
        assertFalse(s.config().has("maxQueries"));assertFalse(s.config().has("maxModels"));assertFalse(s.config().has("maxTokens"));
        s.recordUsage(1,1,1000,NOW);
        assertEquals(21,s.usage(NOW).optLong("queries"));assertEquals(31,s.usage(NOW).optLong("models"));
        assertEquals(201000,s.usage(NOW).optLong("reservedTokens"));
        assertEquals(0,s.usage(NOW+24*AutomationState.HOUR).optLong("queries"));
    }
    @Test public void failedQueriesRetainSummaryAndEventuallyPause(){
        AutomationState s=enabled();String id=event(s);s.checked(id,sources(),change(),NOW);
        for(int i=0;i<4;i++)s.failed(id,NOW+i,"offline");
        JSONObject row=s.events().optJSONObject(id);
        assertEquals("发布新版本，新增离线模式",row.optString("summary"));
        assertEquals("retry-paused",row.optString("status"));assertTrue(s.due(Long.MAX_VALUE).isEmpty());
    }
    @Test public void changedFactsAreNotRenotifiedAndQuietHoursDefer(){
        AutomationState s=enabled();String id=event(s);s.checked(id,sources(),change(),NOW);
        assertEquals(0,s.notices(NOW,false).length());
        JSONArray pending=s.notices(NOW+11*60000,false);assertEquals(1,pending.length());
        s.delivered(pending,NOW+11*60000);s.checked(id,sources(),change(),NOW+12*60000);
        assertEquals(0,s.notices(NOW+24*AutomationState.HOUR,false).length());
        assertEquals(1,s.events().optJSONObject(id).optJSONArray("timeline").length());
    }
    @Test public void unverifiedSourceDoesNotReplaceVerifiedSummary(){
        AutomationState s=enabled();String id=event(s);s.checked(id,sources(),change(),NOW);
        JSONObject c=change();AutomationState.put(c,"factKey","rumor");AutomationState.put(c,"summary","未经核实的改动");AutomationState.put(c,"verified",false);
        s.checked(id,sources(),c,NOW+1000);
        assertEquals("发布新版本，新增离线模式",s.events().optJSONObject(id).optString("summary"));
        assertEquals("未经核实的改动",s.events().optJSONObject(id).optString("unverifiedSummary"));
    }
    @Test public void archivedEventsStopAndUserCanExplicitlyResume(){
        AutomationState s=enabled();String id=event(s);s.eventAction(id,"archive",NOW);
        assertTrue(s.due(NOW+30*24*AutomationState.HOUR).isEmpty());
        s.eventAction(id,"resume",NOW);assertEquals(1,s.due(NOW).size());
    }
    @Test public void fingerprintIgnoresOrderingAndPunctuation(){
        JSONArray rows=sources(),reverse=new JSONArray().put(rows.opt(1)).put(rows.opt(0));
        assertEquals(AutomationState.fingerprint(rows),AutomationState.fingerprint(reverse));
    }
    @Test public void staleEventRequiresFreshSearchButUnrelatedQuestionDoesNot(){
        AutomationState s=enabled();String id=event(s);s.checked(id,sources(),change(),NOW);
        assertFalse(s.needsFreshQuery("公开软件发布",NOW+1000));
        assertTrue(s.needsFreshQuery("公开软件发布",NOW+25*AutomationState.HOUR));
        assertFalse(s.needsFreshQuery("晚饭吃什么",NOW+25*AutomationState.HOUR));
    }
    @Test public void oneSourceStaysPendingAndCannotNotify(){
        AutomationState s=enabled();String id=event(s);s.checked(id,new JSONArray().put(sources().opt(0)),change(),NOW);
        assertEquals("pending",s.events().optJSONObject(id).optString("validity"));
        assertEquals(0,s.notices(NOW+12*60000,false).length());
    }
    @Test public void notificationPermissionDoesNotConsumeStateInPurePreparation(){
        AutomationState s=enabled();String id=event(s);s.checked(id,sources(),change(),NOW);
        assertEquals(1,s.notices(NOW+12*60000,false).length());
        assertEquals(1,s.notices(NOW+12*60000,false).length());
    }
    @Test public void invalidModelEvidenceCannotWriteProgress(){
        JSONObject result=change();AutomationState.put(result,"evidence","不存在于任何来源中的一段文本");
        assertFalse(MemoryAutomation.validated(result,sources(),NOW).optBoolean("changed"));
    }
    @Test public void deletedDailyRecordIsTombstoned(){
        AutomationState s=enabled();s.calendar(NOW);
        s.days().remove("2026-11-25");AutomationState.put(s.root.optJSONObject("deletedDays"),"2026-11-25",NOW);
        // calendar's current-day placeholder must also respect deletion.
        s.calendar(NOW);assertFalse(s.days().has("2026-11-25"));
    }
    @Test public void republicationOfAnOlderEventDoesNotCreateProgress(){
        AutomationState s=enabled();String id=event(s);s.checked(id,sources(),change(),NOW);
        JSONObject old=change();AutomationState.put(old,"eventAt","2026-10-01");AutomationState.put(old,"factKey","older");
        AutomationState.put(old,"summary","旧新闻再次发布");
        s.checked(id,sources(),old,NOW+1000);
        assertEquals(1,s.events().optJSONObject(id).optJSONArray("timeline").length());
        assertEquals("发布新版本，新增离线模式",s.events().optJSONObject(id).optString("summary"));
    }
    @Test public void editingOrPausingAnEventInvalidatesAnOutstandingRequest(){
        AutomationState s=enabled();String id=event(s);
        AutomationState.put(s.events().optJSONObject(id),"requestId","old-request");
        event(s);assertFalse(s.events().optJSONObject(id).has("requestId"));
        AutomationState.put(s.events().optJSONObject(id),"requestId","second-request");
        s.eventAction(id,"pause",NOW);
        assertFalse(s.events().optJSONObject(id).has("requestId"));assertTrue(s.due(NOW).isEmpty());
    }
    @Test public void relatedPublicQueriesShareTheSameCanonicalKey(){
        assertEquals(AutomationState.queryKey("软件X 官方 最新消息"),AutomationState.queryKey("软件X 查询进展"));
        assertNotEquals(AutomationState.queryKey("软件X"),AutomationState.queryKey("软件Y"));
    }
    @Test public void finalVerificationRequiresActualQuotesFromTwoSources(){
        JSONObject result=change();
        JSONArray proofs=new JSONArray().put(JsonData.object("url","https://example.com/news","quote","官方宣布今天正式发布新版本"))
            .put(JsonData.object("url","https://example.org/report","quote","官方宣布今天正式发布新版本"));
        AutomationState.put(result,"supports",proofs);
        assertTrue(MemoryAutomation.validated(result,sources(),NOW).optBoolean("verified"));
        proofs.remove(1);result=change();AutomationState.put(result,"supports",proofs);
        assertFalse(MemoryAutomation.validated(result,sources(),NOW).optBoolean("verified"));
    }
}
