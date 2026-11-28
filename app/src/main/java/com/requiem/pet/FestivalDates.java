package com.requiem.pet;

import android.icu.util.ChineseCalendar;
import android.icu.util.Calendar;
import android.icu.util.TimeZone;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Public festival dates, independently of personal Calendar Provider permissions. */
final class FestivalDates {
    static final class Rule {
        final String name,description;final int month,day;final boolean lunar,eve;
        Rule(String name,int month,int day,boolean lunar,String description){this(name,month,day,lunar,false,description);}
        Rule(String name,int month,int day,boolean lunar,boolean eve,String description){this.name=name;this.month=month;this.day=day;this.lunar=lunar;this.eve=eve;this.description=description;}
    }
    private static final Rule[] RULES={
        new Rule("重阳节",9,9,true,"农历九月初九"),new Rule("春节",1,1,true,"农历正月初一"),
        new Rule("元宵节",1,15,true,"农历正月十五"),new Rule("端午节",5,5,true,"农历五月初五"),
        new Rule("中秋节",8,15,true,"农历八月十五"),new Rule("七夕",7,7,true,"农历七月初七"),
        new Rule("中元节",7,15,true,"农历七月十五"),new Rule("腊八节",12,8,true,"农历腊月初八"),
        new Rule("除夕",12,0,true,true,"农历年末最后一天"),
        new Rule("元旦",1,1,false,"公历1月1日"),new Rule("劳动节",5,1,false,"公历5月1日"),
        new Rule("国庆节",10,1,false,"公历10月1日"),new Rule("教师节",9,10,false,"公历9月10日"),
        new Rule("儿童节",6,1,false,"公历6月1日"),new Rule("妇女节",3,8,false,"公历3月8日"),
        new Rule("植树节",3,12,false,"公历3月12日"),new Rule("建军节",8,1,false,"公历8月1日"),
        new Rule("情人节",2,14,false,"公历2月14日"),new Rule("圣诞节",12,25,false,"公历12月25日")
    };
    interface Resolver { LocalDate resolve(Rule rule,int year); }
    static Rule single(String query){
        if(query==null)return null;Rule match=null;
        for(Rule rule:RULES){String alias=rule.name.endsWith("节")?rule.name.substring(0,rule.name.length()-1):rule.name;
            if(query.contains(rule.name)||alias.length()>1&&query.contains(alias)){if(match!=null)return null;match=rule;}}
        return match;
    }
    static boolean requested(String query){
        return single(query)!=null&&!WebSearchPolicy.explicit(query)&&query.matches("(?s).*(什么时候|几月|几号|哪天|哪一天|哪日|日期|还有几天|几月几日).*" )&&!query.matches("(?s).*(放假|调休|法定|休息|补班|安排|习俗|由来|怎么过|为什么|推荐).*");
    }
    static LocalDate resolveIcu(Rule rule,int year){
        if(year<1900||year>2100)throw new IllegalArgumentException("本机节日换算仅支持1900–2100年，请联网核实其他年份");
        if(!rule.lunar)return LocalDate.of(year,rule.month,rule.day);
        ZoneId china=ZoneId.of("Asia/Shanghai");
        ChineseCalendar lunar=new ChineseCalendar(TimeZone.getTimeZone(china.getId()));
        LocalDate start=LocalDate.of(year,1,1),end=start.plusYears(1);
        lunar.setTimeInMillis(start.atTime(12,0).atZone(china).toInstant().toEpochMilli());
        for(LocalDate day=start;day.isBefore(end);day=day.plusDays(1)){
            int month=lunar.get(Calendar.MONTH)+1,date=lunar.get(Calendar.DAY_OF_MONTH);
            if(lunar.get(Calendar.IS_LEAP_MONTH)==0&&month==rule.month&&(rule.eve?date==lunar.getActualMaximum(Calendar.DAY_OF_MONTH):date==rule.day))return day;
            lunar.add(Calendar.DAY_OF_MONTH,1);
        }
        throw new IllegalArgumentException("本机未换算出该年节日日期，可联网核实");
    }
    static JSONObject lookup(String query,LocalDate today,Resolver resolver){
        Rule rule=single(query);if(rule==null)return JsonData.object("status","not_single_festival");
        int year=today.getYear();boolean explicit=false;
        Matcher specified=Pattern.compile("(?<![0-9])([12][0-9]{3})年").matcher(query);
        if(specified.find()){year=Integer.parseInt(specified.group(1));explicit=true;if(specified.find())return JsonData.object("status","multiple_years");}
        else if(query.contains("后年")){year+=2;explicit=true;}
        else if(query.contains("明年")){year++;explicit=true;}
        else if(query.contains("去年")){year--;explicit=true;}
        else if(query.contains("今年"))explicit=true;
        try{
            LocalDate date=resolver.resolve(rule,year);
            if(!explicit&&date.isBefore(today))date=resolver.resolve(rule,year+1);
            return JsonData.object("status","ready","festival",rule.name,"rule",rule.description,"gregorian_date",date.toString(),"weekday",date.format(DateTimeFormatter.ofPattern("EEEE",Locale.SIMPLIFIED_CHINESE)),"year_selection",explicit?"specified_year":"next_occurrence","reference_date",today.toString(),"calendar_basis","中国日历（Asia/Shanghai）","days_until",java.time.temporal.ChronoUnit.DAYS.between(today,date));
        }catch(RuntimeException failure){return JsonData.object("status","conversion_unavailable","festival",rule.name,"rule",rule.description);}
    }
    static JSONObject lookup(String query,ZonedDateTime now){return lookup(query,now.toLocalDate(),FestivalDates::resolveIcu);}
    static String answer(JSONObject data){
        if(!data.optString("status").equals("ready"))return "知道这个节日的历法规则，但本次未完成指定年份的公历换算；可明确说“搜索这个节日的公历日期”继续核实。这不代表无法读取手机当前公历日期。";
        String prefix="next_occurrence".equals(data.optString("year_selection"))?"下一次":"所查年份的";
        long days=data.optLong("days_until");
        return prefix+data.optString("festival")+"是公历 "+data.optString("gregorian_date")+"（"+data.optString("weekday")+"），"+data.optString("rule")+"。"+(days==0?"就是今天。":days>0?"距离今天还有"+days+"天。":"该日期已经过去。");
    }
    static void enrich(JSONObject request,String question,ZonedDateTime now)throws JSONException{
        if(single(question)==null)return;
        enrich(request,lookup(question,now));
    }
    static void enrich(JSONObject request,JSONObject data)throws JSONException{
        JSONObject system=request.getJSONArray("messages").getJSONObject(0);
        system.put("content",system.getString("content")+"\n【本轮所问节日的公历换算结果】"+data+"\n这是软件按指定年份/下一次节日实际换算的数据，独立于个人日历开关和权限，不是仅提供今天的农历。status=ready时直接使用gregorian_date回答该节日什么时候，不得说查不到公历或以模型不能访问手机为由拒绝。未指定年份取未过去的下一次；明确年份按指定年份，已经过去也不能擅自改成下一年。失败只表示本次节日换算未完成，不等于手机公历不可读取。不得把节日日期当成法定放假调休，放假调休需另核实。" );
    }
}
