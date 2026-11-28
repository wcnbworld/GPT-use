package com.requiem.pet;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Explicit local timer intents; questions and chat never start a timer. */
final class TimerCommand {
    final String kind;
    final long millis;
    private static final String NUMBER="(?:[0-9]+(?:\\.[0-9]+)?|[零〇一二两三四五六七八九十百]+)";
    private static final String UNIT="(?:小时|分钟|分|秒钟|秒)";
    static final String DURATION="(?:"+NUMBER+"(?:个)?半?"+UNIT+"半?|半(?:个)?"+UNIT+")+";
    private TimerCommand(String kind,long millis){this.kind=kind;this.millis=millis;}
    private static String clean(String raw){return raw==null?"":raw.trim().replaceFirst("[。！!]+$","").replaceFirst("^(请帮我|帮我|请)","").replaceAll("\\s+","");}
    static boolean matches(String raw){
        String s=clean(raw);
        if(s.matches("(停止|关闭|取消)(铃声|响铃)"))return true;
        if(s.matches("(取消|停止|结束)(倒计时|计时)|((倒计时|计时)(还剩多久|剩余时间))"))return true;
        return s.matches("^(开始|启动|设置|设一个|设定)?(倒计时|计时).*?") && !s.matches(".*([?？]|怎么|如何|为什么|能不能|是否).*?");
    }
    static TimerCommand parse(String raw){
        String s=clean(raw);
        if(s.matches("(停止|关闭|取消)(铃声|响铃)"))return new TimerCommand("silence",0);
        if(s.matches("(取消|停止|结束)(倒计时|计时)"))return new TimerCommand("cancel",0);
        if(s.matches("(倒计时|计时)(还剩多久|剩余时间)"))return new TimerCommand("remaining",0);
        s=s.replaceFirst("^(开始|启动|设置|设一个|设定)?(倒计时|计时)","").replaceFirst("(的倒计时|后提醒我|后提醒|后)$","");
        Pattern units=Pattern.compile("("+NUMBER+"|半)(?:个)?(半)?("+UNIT+")(半)?");
        Matcher m=units.matcher(s);double seconds=0;int end=0;int lastUnit=4;
        while(m.find()){
            if(m.start()!=end)throw invalid();
            String u=m.group(3);int rank=u.equals("小时")?3:u.startsWith("分")?2:1;
            if(rank>=lastUnit)throw invalid();lastUnit=rank;
            String amount=m.group(1);boolean extraHalf=m.group(2)!=null||m.group(4)!=null;
            if(extraHalf&&(amount.equals("半")||amount.contains(".")||(m.group(2)!=null&&m.group(4)!=null)))throw invalid();
            double number=amount.equals("半")?0.5:number(amount);
            if(extraHalf)number+=0.5;
            seconds+=number*(rank==3?3600:rank==2?60:1);end=m.end();
        }
        if(end==0||end!=s.length()||seconds<1||seconds>86400)throw invalid();
        return new TimerCommand("start",Math.round(seconds*1000));
    }
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("请说“计时两分半”“倒计时5分钟”或“计时30秒”，时长为1秒到24小时");}
    private static double number(String s){
        if(s.matches("[0-9]+(?:\\.[0-9]+)?"))return Double.parseDouble(s);
        int total=0,digit=0;
        for(char c:s.toCharArray()){
            if(c=='十'||c=='百'){total+=(digit==0?1:digit)*(c=='十'?10:100);digit=0;}
            else {digit="零一二三四五六七八九".indexOf(c=='两'?'二':c=='〇'?'零':c);if(digit<0)throw invalid();}
        }
        return total+digit;
    }
    static String duration(long millis){long sec=(millis+999)/1000;if(sec<=0)return "0秒";return (sec/3600>0?sec/3600+"小时":"")+(sec%3600/60>0?sec%3600/60+"分钟":"")+(sec%60>0?sec%60+"秒":"");}
}
