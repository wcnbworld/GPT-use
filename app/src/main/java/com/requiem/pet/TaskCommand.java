package com.requiem.pet;

import java.time.*;
import java.util.regex.*;

/** Explicit local notes and one-shot reminders; malformed times never become a chat promise. */
final class TaskCommand {
    final String text,kind,tags;
    final long due;
    private static final String NUMBER="[0-9零〇一二两三四五六七八九十百]+";
    private static final String[] NOTES={"添加笔记","新增笔记","记个笔记","记一下","记录一下","记下来","记一笔"};
    private static final String[] TODOS={"添加待办","新增待办","记个待办"};
    private static final String[] MARKERS={"提醒我","提醒","叫我"};
    TaskCommand(String text,long due){this(text,due,"todo","");}
    TaskCommand(String text,long due,String kind,String tags){this.text=text;this.due=due;this.kind=kind;this.tags=tags;}
    static String clean(String raw){return raw==null?"":raw.trim().replaceFirst("[。！!]+$","").replaceFirst("^(请帮我|帮我|请)","").trim();}
    private static boolean starts(String s,String[] prefixes){for(String p:prefixes)if(s.startsWith(p))return true;return false;}
    static boolean matches(String raw){
        if(ManualPurchase.matches(raw)||LifeMemory.saveCurrent(raw))return false;
        String s=clean(raw).replaceAll("\\s+","");
        if(starts(s,NOTES)||starts(s,TODOS))return true;
        if(s.matches(".*([?？]|怎么|如何|为什么|能不能|是否).*"))return false;
        if(s.matches("^(设置|设定|设一个|定一个)(闹钟|提醒).*" )||s.startsWith("设置提醒")||s.startsWith("提醒我")||s.startsWith("提醒"))return true;
        boolean timed=s.matches("^(今天|明天|后天|过|再过|凌晨|早上|上午|中午|下午|晚上|半|"+NUMBER+").*");
        return timed&&(s.contains("提醒")||s.contains("叫我"));
    }
    static TaskCommand parse(String raw,long now,ZoneId zone){
        String original=clean(raw);
        for(String prefix:NOTES)if(original.replaceAll("\\s+","").startsWith(prefix)){
            // Keep note body whitespace/newlines; only command words are removed.
            String compactPrefix="^"+String.join("\\s*",prefix.split(""));
            String note=original.replaceFirst(compactPrefix,"").trim().replaceFirst("^[，,：:]","").trim();
            if(note.isEmpty()||note.length()>4000)throw new IllegalArgumentException("请说“记一下”后接要保存的笔记内容（最多4000字）");
            return new TaskCommand(note,0,"note","");
        }
        for(String prefix:TODOS)if(original.startsWith(prefix))return new TaskCommand(body(original.substring(prefix.length())),0);
        String s=original.replaceAll("\\s+","").replaceAll("[，,]","");
        String kind=s.matches("^(设置|设定|设一个|定一个)闹钟.*")?"alarm":"todo";
        s=s.replaceFirst("^(设置|设定|设一个|定一个)(闹钟|提醒)","");
        for(String marker:MARKERS)if(s.startsWith(marker)){s=s.substring(marker.length());break;}
        s=s.replaceFirst("^(再过|过)","");
        int marker=-1;String markerText="";
        for(String candidate:MARKERS){int at=s.indexOf(candidate);if(at>=0&&(marker<0||at<marker)){marker=at;markerText=candidate;}}
        String time=marker>=0?s.substring(0,marker):s,task=marker>=0?s.substring(marker+markerText.length()):"";
        Matcher relative=Pattern.compile("^("+TimerCommand.DURATION+")(?:之后|以后|后)?(.*)$").matcher(time);
        if(relative.matches()){
            if(marker>=0&&!relative.group(2).isEmpty())throw guidance();
            String duration=relative.group(1).replace("个","");
            long millis;
            try{millis=TimerCommand.parse("计时"+duration).millis;}catch(IllegalArgumentException invalid){throw new IllegalArgumentException("提醒时长需为1秒到24小时，例如“2分钟后提醒我”");}
            return new TaskCommand(reminderBody(marker>=0?task:relative.group(2)),now+millis,kind,"");
        }
        Matcher absolute=Pattern.compile("^(今天|明天|后天)?(凌晨|早上|上午|中午|下午|晚上)?("+NUMBER+")(点|:|：)(半|一刻|三刻|"+NUMBER+"分?)?(.*)$").matcher(time);
        if(!absolute.matches())throw guidance();
        if(marker>=0&&!absolute.group(6).isEmpty())throw guidance();
        String day=absolute.group(1),period=absolute.group(2),minutePart=absolute.group(5);
        int hour=integer(absolute.group(3)),minute=minutePart==null?0:minutePart.equals("半")?30:minutePart.equals("一刻")?15:minutePart.equals("三刻")?45:integer(minutePart.replace("分",""));
        if(period!=null){if(hour<1||hour>12)throw invalid();if(period.equals("下午")||period.equals("晚上")||period.equals("中午")){if(hour<12)hour+=12;}else if(hour==12)hour=0;}
        if(hour>23||minute>59)throw invalid();
        ZonedDateTime current=Instant.ofEpochMilli(now).atZone(zone);
        LocalDate date=current.toLocalDate().plusDays("明天".equals(day)?1:"后天".equals(day)?2:0);
        LocalDateTime desired=LocalDateTime.of(date,LocalTime.of(hour,minute));
        if(zone.getRules().getValidOffsets(desired).size()!=1)throw new IllegalArgumentException("该时间位于夏令时切换，请指定其他时间");
        long due=desired.atZone(zone).toInstant().toEpochMilli();
        if(due<=now){if(day!=null)throw new IllegalArgumentException("这个提醒时间已经过去，请指定明天或其他时间");desired=desired.plusDays(1);if(zone.getRules().getValidOffsets(desired).size()!=1)throw new IllegalArgumentException("该时间位于夏令时切换，请指定其他时间");due=desired.atZone(zone).toInstant().toEpochMilli();}
        return new TaskCommand(reminderBody(marker>=0?task:absolute.group(6)),due,kind,"");
    }
    private static int integer(String value){if(value.matches("[0零〇]+"))return 0;return (int)(TimerCommand.parse("计时"+value+"秒").millis/1000);}
    private static String reminderBody(String value){String text=value==null?"":value.trim().replaceFirst("^[，,：:]","").trim().replaceFirst("^叫我","");return text.isEmpty()?"通用提醒":body(text);}
    static String body(String value){String text=value==null?"":value.trim().replaceFirst("^[，,：:]","").trim();if(text.isEmpty()||text.length()>200)throw new IllegalArgumentException("请提供1到200字的事项内容");return text;}
    private static IllegalArgumentException guidance(){return new IllegalArgumentException("没有识别到明确时间，提醒尚未创建。请说“2分钟后提醒我”或“明天下午3点提醒我取快递”");}
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("提醒时间无效，请检查小时和分钟");}
}
