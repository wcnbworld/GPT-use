package com.requiem.pet;

import java.time.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class FestivalDatesTest {
    // Date fixtures were cross-checked with host ICU 76; Android ICU itself needs device testing.
    private final FestivalDates.Resolver fixture=(rule,year)->{
        assertEquals("重阳节",rule.name);assertEquals(9,rule.month);assertEquals(9,rule.day);assertTrue(rule.lunar);
        if(year==2026)return LocalDate.of(2026,10,18);
        if(year==2027)return LocalDate.of(2027,10,8);
        throw new IllegalArgumentException("fixture year not available");
    };
    @Test public void exactReportedQuestionUsesConversionWithoutPermissionsOrModel(){
        assertTrue(FestivalDates.requested("什么时候重阳节"));
        JSONObject result=FestivalDates.lookup("什么时候重阳节",LocalDate.of(2026,10,17),fixture);
        assertEquals("2026-10-18",result.optString("gregorian_date"));
        String text=FestivalDates.answer(result);
        assertTrue(text.contains("星期日"));assertTrue(text.contains("农历九月初九"));assertTrue(text.contains("还有1天"));
        assertFalse(text.contains("查不到公历"));
    }
    @Test public void unspecifiedYearMeansNextOccurrenceButExplicitYearDoesNotChange(){
        LocalDate today=LocalDate.of(2026,10,19);
        assertEquals("2027-10-08",FestivalDates.lookup("重阳节哪天",today,fixture).optString("gregorian_date"));
        assertEquals("2026-10-18",FestivalDates.lookup("今年重阳节哪天",today,fixture).optString("gregorian_date"));
        assertEquals("2026-10-18",FestivalDates.lookup("2026年重阳节几号",today,fixture).optString("gregorian_date"));
        assertEquals("2027-10-08",FestivalDates.lookup("明年重阳节什么时候",today,fixture).optString("gregorian_date"));
        assertEquals(0,FestivalDates.lookup("重阳节哪天",LocalDate.of(2026,10,18),fixture).optLong("days_until"));
    }
    @Test public void holidayLeaveAndExplicitSearchAreNotReplacedByFixedDateConversion(){
        assertFalse(FestivalDates.requested("搜索重阳节公历日期"));
        assertFalse(FestivalDates.requested("今年国庆节几号放假调休"));
        assertFalse(FestivalDates.requested("春节和端午分别哪天"));
        assertFalse(FestivalDates.requested("重阳节有什么习俗"));
        assertEquals(LocalDate.of(2027,1,1),FestivalDates.resolveIcu(FestivalDates.single("元旦什么时候"),2027));
        JSONObject unknown=FestivalDates.lookup("2028年重阳节是哪天",LocalDate.of(2026,1,1),fixture);
        assertEquals("conversion_unavailable",unknown.optString("status"));assertFalse(unknown.has("gregorian_date"));
    }
    @Test public void requestedFestivalDateEntersActualRequestEvenWithDisabledPersonalCalendar()throws Exception{
        JSONObject request=AiProtocol.request("test-model","人设",new JSONArray(),"重阳节适合做什么",null,false);
        CalendarSchedule.enrich(request,CalendarSchedule.context(JsonData.object("status","disabled")));
        FestivalDates.enrich(request,FestivalDates.lookup("什么时候重阳节",LocalDate.of(2026,10,17),fixture));
        String system=request.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(system.contains("2026-10-18"));assertTrue(system.contains("农历九月初九"));
        assertTrue(system.contains("独立于个人日历开关和权限"));assertTrue(system.contains("放假调休需另核实"));
        assertTrue(system.indexOf("本轮所问节日的公历换算结果")>system.indexOf("本轮日历运行时状态"));
    }
}
