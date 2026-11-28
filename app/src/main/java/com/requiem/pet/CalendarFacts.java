package com.requiem.pet;

import android.icu.util.ChineseCalendar;
import android.icu.util.Calendar;
import android.icu.util.TimeZone;
import java.time.ZonedDateTime;
import org.json.JSONArray;
import org.json.JSONObject;

/** Public date facts only; no Calendar Provider, personal events, or holiday leave inference. */
final class CalendarFacts {
    static void populate(JSONObject out,ZonedDateTime now){
        try{out.put("gregorian_date",now.toLocalDate().toString()).put("weekday",now.getDayOfWeek().getValue());}catch(Exception ignored){}
        int month=0,day=0,length=0;boolean leap=false;
        try{
            ChineseCalendar lunar=new ChineseCalendar(TimeZone.getTimeZone(now.getZone().getId()));
            lunar.setTimeInMillis(now.toInstant().toEpochMilli());
            month=lunar.get(Calendar.MONTH)+1;day=lunar.get(Calendar.DAY_OF_MONTH);leap=lunar.get(Calendar.IS_LEAP_MONTH)==1;
            length=lunar.getActualMaximum(Calendar.DAY_OF_MONTH);
            out.put("lunar_date",lunarDate(month,day,leap)).put("lunar_leap_month",leap);
        }catch(RuntimeException|org.json.JSONException ignored){month=0;day=0;length=0;}
        try{out.put("calendar_common_observances",observances(now.getMonthValue(),now.getDayOfMonth(),month,day,leap,length));}catch(Exception ignored){}
    }
    static String lunarDate(int month,int day,boolean leap){
        if(month<1||month>12||day<1||day>30)throw new IllegalArgumentException("农历日期无效");
        String[] months={"正","二","三","四","五","六","七","八","九","十","冬","腊"};
        String[] digits={"一","二","三","四","五","六","七","八","九","十"};
        String date=day<=10?"初"+digits[day-1]:day<20?"十"+digits[day-11]:day==20?"二十":day<30?"廿"+digits[day-21]:"三十";
        return "农历"+(leap?"闰":"")+months[month-1]+"月"+date;
    }
    static JSONArray observances(int month,int day,int lunarMonth,int lunarDay,boolean leap,int lunarLength){
        JSONArray result=new JSONArray();
        String solar=month+"-"+day;
        switch(solar){
            case "1-1":result.put("元旦");break;
            case "2-14":result.put("情人节");break;
            case "3-8":result.put("妇女节");break;
            case "3-12":result.put("植树节");break;
            case "5-1":result.put("劳动节");break;
            case "6-1":result.put("儿童节");break;
            case "8-1":result.put("建军节");break;
            case "9-10":result.put("教师节");break;
            case "10-1":result.put("国庆节");break;
            case "12-25":result.put("圣诞节");break;
            default:break;
        }
        if(!leap){
            switch(lunarMonth+"-"+lunarDay){
                case "1-1":result.put("春节（正月初一）");break;
                case "1-15":result.put("元宵节");break;
                case "5-5":result.put("端午节");break;
                case "7-7":result.put("七夕");break;
                case "7-15":result.put("中元节");break;
                case "8-15":result.put("中秋节");break;
                case "9-9":result.put("重阳节");break;
                case "12-8":result.put("腊八节");break;
                default:break;
            }
            if(lunarMonth==12&&(lunarLength==29||lunarLength==30)&&lunarDay==lunarLength)result.put("除夕");
        }
        return result;
    }
    static boolean publicQuery(String query){
        return query!=null&&!query.matches("(?s).*(我的|日程|订单|验证码|密码|密钥|提醒我).*")
            &&query.matches("(?s).*(节日|节假日|放假|调休|补班|工作日|休息日|农历|阴历|节气|黄历|清明|春节|端午|中秋|国庆|元宵|冬至|夏至|元旦|劳动节|儿童节|教师节|七夕|重阳|除夕|腊八).*");
    }
    static String anchorQuery(String query,ZonedDateTime now){
        if(!publicQuery(query))return query;
        String anchored="以手机本地公历日期"+now.toLocalDate()+"为今天的基准；中国大陆放假调休须核对当年正式安排。问题："+query;
        if(anchored.length()>400)throw new IllegalArgumentException("日历节日问题过长，请缩短后再查（需附上当前日期以核准年份）");
        return anchored;
    }
    static String answer(JSONObject data){
        StringBuilder result=new StringBuilder("手机日历：").append(data.optString("local_time",data.optString("gregorian_date","暂时无法读取公历日期")));
        result.append("；").append(data.optString("lunar_date","农历暂时无法读取")).append("。");
        JSONArray days=data.optJSONArray("calendar_common_observances");
        if(days!=null&&days.length()>0){result.append("常见节日／纪念日：");for(int i=0;i<days.length();i++){if(i>0)result.append("、");result.append(days.optString(i));}result.append("。");}
        else result.append("本机常见节日表未匹配到今天，不能据此认定今天没有其他节日。");
        return result.append("放假、补班及调休需按当年正式安排另查。").toString();
    }
}
