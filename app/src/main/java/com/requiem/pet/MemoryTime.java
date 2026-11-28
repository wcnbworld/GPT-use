package com.requiem.pet;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import org.json.JSONObject;

final class MemoryTime {
    static ZoneId zone(String value){return value.isEmpty()?ZoneId.systemDefault():ZoneId.of(value);}
    static String day(long at,String zone){return Instant.ofEpochMilli(at).atZone(zone(zone)).toLocalDate().toString();}
    static JSONObject range(String text,long at,String zone){
        LocalDate today=Instant.ofEpochMilli(at).atZone(zone(zone)).toLocalDate();
        LocalDate start=today,end=today.plusDays(1);
        if(text.contains("前天"))start=today.minusDays(2);
        else if(text.contains("昨天"))start=today.minusDays(1);
        else if(text.contains("上周")){
            end=today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));start=end.minusWeeks(1);
        }else if(text.contains("上个月")){
            end=today.withDayOfMonth(1);start=end.minusMonths(1);
        }else if(text.contains("本周")){
            start=today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));end=start.plusWeeks(1);
        }else if(text.contains("本月")){
            start=today.withDayOfMonth(1);end=start.plusMonths(1);
        }else if(text.contains("明天"))start=today.plusDays(1);
        else if(text.contains("后天"))start=today.plusDays(2);
        if(!text.matches("(?s).*(上周|本周|上个月|本月).*"))end=start.plusDays(1);
        return JsonData.object("start",start.toString(),"endExclusive",end.toString(),"zone",zone(zone).getId());
    }
    static String context(String prompt,long at,String zone){
        return "\n当前系统时间 "+Instant.ofEpochMilli(at).atZone(zone(zone))+
            "。相对日期范围 "+range(prompt,at,zone)+"。记忆中的事件时间与当前时间分开判断，旧状态需核实。";
    }
}
