package com.requiem.pet;

import org.junit.Test;
import org.json.*;
import java.time.*;
import static org.junit.Assert.*;

public class CalendarFactsTest {
    @Test public void lunarNamesAndLeapMonthsAreUnambiguous(){
        assertEquals("农历正月初一",CalendarFacts.lunarDate(1,1,false));
        assertEquals("农历闰六月廿九",CalendarFacts.lunarDate(6,29,true));
        assertEquals("农历腊月三十",CalendarFacts.lunarDate(12,30,false));
        for(int n:new int[]{0,31})try{CalendarFacts.lunarDate(1,n,false);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void traditionalFestivalsDoNotRepeatInLeapMonthsAndEveMayBeDay29(){
        assertTrue(CalendarFacts.observances(2,17,1,1,false,30).toString().contains("春节"));
        assertFalse(CalendarFacts.observances(2,17,1,1,true,30).toString().contains("春节"));
        assertTrue(CalendarFacts.observances(1,28,12,29,false,29).toString().contains("除夕"));
        assertFalse(CalendarFacts.observances(1,28,12,29,false,30).toString().contains("除夕"));
        assertTrue(CalendarFacts.observances(10,1,8,15,false,30).length()==2);
    }
    @Test public void missingFestivalIsNotProofOfNoFestivalOrPublicHoliday(){
        String answer=CalendarFacts.answer(JsonData.object("local_time","2026-10-17 星期六","calendar_common_observances",new JSONArray()));
        assertTrue(answer.contains("不能据此认定"));assertTrue(answer.contains("当年正式安排"));assertTrue(answer.contains("农历暂时无法读取"));
    }
    @Test public void publicHolidaySearchReceivesThePhoneDateButNotItsPrivateFacts(){
        ZonedDateTime now=ZonedDateTime.of(2026,10,17,0,30,0,0,ZoneId.of("Asia/Shanghai"));
        String query=CalendarFacts.anchorQuery("明天是补班还是休息日",now);
        assertTrue(query.contains("2026-10-17"));assertFalse(query.contains("Asia/Shanghai"));
        assertTrue(WebSearchPolicy.wanted(true,"auto","今天几号，有什么节日",false,false,false));
        assertTrue(WebSearchPolicy.wanted(true,"auto","今年国庆几月几号放假调休",false,false,false));
        assertFalse(WebSearchPolicy.wanted(true,"auto","今天星期几",false,false,false));
        assertFalse(WebSearchPolicy.wanted(true,"auto","我的日程有哪些",false,false,false));
        assertEquals("公开新闻",CalendarFacts.anchorQuery("公开新闻",now));
    }
}
