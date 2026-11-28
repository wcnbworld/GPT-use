package com.requiem.pet;

import java.time.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CalendarScheduleTest {
    @Test public void capabilityQuestionsAreResolvedLocallyWithoutSearchingOrInventingAccess(){
        for(String q:new String[]{"你能看日历吗","你是不是看不了日历","你能读取我的日历吗"}){
            assertTrue(q,CalendarSchedule.capabilityQuestion(q));
            assertFalse(WebSearchPolicy.wanted(true,"auto",q,false,false,false));
        }
        assertFalse(CalendarSchedule.capabilityQuestion("你能看看我明天的日程吗"));
        String disabled=CalendarSchedule.capabilityAnswer(JsonData.object("status","disabled"));
        assertTrue(disabled.contains("软件读取后提供给当前聊天模型"));assertTrue(disabled.contains("设置 → 手机日历"));
        String ready=CalendarSchedule.capabilityAnswer(JsonData.object("status","ready","events",new JSONArray()));
        assertTrue(ready.contains("查询成功"));assertTrue(ready.contains("0条"));assertFalse(ready.contains("读取失败"));
    }
    @Test public void actualRequestGetsCalendarStateEvenWhenDisabledAndAfterOldDenial()throws Exception{
        JSONArray history=new JSONArray().put(JsonData.object("role","assistant","content","我看不了日历"));
        JSONObject request=AiProtocol.request("test-model","人设",history,"我明天忙不忙",null,false);
        CalendarSchedule.enrich(request,CalendarSchedule.context(JsonData.object("status","ready","events",new JSONArray().put(CalendarSchedule.event("项目讨论",0,3600000,false,ZoneOffset.UTC)))));
        String system=request.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(system.contains("项目讨论"));assertTrue(system.contains("本轮日历运行时状态"));assertTrue(system.contains("纠正历史回复"));
        assertEquals("我明天忙不忙",request.getJSONArray("messages").getJSONObject(2).getString("content"));
        JSONObject disabled=AiProtocol.request("test-model","人设",new JSONArray(),"你好",null,false);
        CalendarSchedule.enrich(disabled,CalendarSchedule.context(JsonData.object("status","disabled")));
        assertTrue(disabled.toString().contains("disabled"));assertFalse(disabled.toString().contains("项目讨论"));
    }
    @Test public void scheduleRangeUsesLocalDaysAndHandlesDst(){
        ZonedDateTime now=ZonedDateTime.of(2026,3,28,20,0,0,0,ZoneId.of("Europe/Berlin"));
        ZonedDateTime[] range=CalendarSchedule.window(now,"明天有什么日程");
        assertEquals(LocalDate.of(2026,3,29),range[0].toLocalDate());
        assertEquals(23,Duration.between(range[0],range[1]).toHours());
        assertEquals(7,Duration.between(CalendarSchedule.window(now,null)[0].toLocalDate().atStartOfDay(ZoneOffset.UTC),CalendarSchedule.window(now,null)[1].toLocalDate().atStartOfDay(ZoneOffset.UTC)).toDays());
    }
    @Test public void allDayDatesStayUtcCalendarDatesInOtherTimezones()throws Exception{
        long begin=Instant.parse("2026-10-17T00:00:00Z").toEpochMilli(),end=Instant.parse("2026-10-18T00:00:00Z").toEpochMilli();
        JSONObject event=CalendarSchedule.event("日程",begin,end,true,ZoneId.of("America/Los_Angeles"));
        assertEquals("2026-10-17",event.getString("start_date"));assertEquals("2026-10-18",event.getString("end_date_exclusive"));
        String answer=CalendarSchedule.answer(JsonData.object("status","ready","events",new JSONArray().put(event)));
        assertTrue(answer.contains("全天 2026-10-17"));assertFalse(answer.contains("至 2026-10-18"));
    }
    @Test public void timezoneExpansionDoesNotIncludeAdjacentAllDayEvents(){
        ZonedDateTime[] range=CalendarSchedule.window(ZonedDateTime.of(2026,10,17,12,0,0,0,ZoneId.of("Asia/Shanghai")),"今天");
        long begin=Instant.parse("2026-10-16T00:00:00Z").toEpochMilli(),end=Instant.parse("2026-10-17T00:00:00Z").toEpochMilli();
        assertFalse(CalendarSchedule.overlaps(CalendarSchedule.event("昨天",begin,end,true,range[0].getZone()),range));
        assertTrue(CalendarSchedule.overlaps(CalendarSchedule.event("今天",end,end+86400000,true,range[0].getZone()),range));
        assertFalse(CalendarSchedule.overlaps(CalendarSchedule.event("明天",end+86400000,end+172800000,true,range[0].getZone()),range));
        assertTrue(CalendarSchedule.overlaps(CalendarSchedule.event("零时事件",range[0].toInstant().toEpochMilli(),range[0].toInstant().toEpochMilli(),false,range[0].getZone()),range));
    }
    @Test public void scheduleDataIsAWhitelistAndPermissionFailuresNeverMeanEmptyCalendar(){
        JSONObject event=CalendarSchedule.event("会".repeat(200),0,3600000,false,ZoneId.of("Asia/Shanghai"));
        assertEquals(120,event.optString("title").length());assertEquals(4,event.length());
        for(String key:new String[]{"location","description","account","calendar_id"})assertFalse(event.has(key));
        assertTrue(CalendarSchedule.answer(JsonData.object("status","permission_required")).contains("设置 → 手机日历"));
        assertTrue(CalendarSchedule.answer(JsonData.object("status","unavailable")).contains("未把读取失败当作没有日程"));
        assertTrue(CalendarSchedule.requested("我明天有什么安排"));
        assertFalse(CalendarSchedule.requested("我明天的安排满了怎么办"));
        assertFalse(CalendarSchedule.requested("明天节日放假安排"));
    }
    @Test public void lunarQuestionsUseLocalFactsInsteadOfCalendarProvider(){
        assertEquals(DeviceInfoQuery.Kind.CALENDAR,DeviceInfoQuery.kind("今天农历几号"));
        assertEquals(DeviceInfoQuery.Kind.CALENDAR,DeviceInfoQuery.kind("看看日历"));
        assertEquals(DeviceInfoQuery.Kind.NONE,DeviceInfoQuery.kind("今天是什么节日"));
    }
}
