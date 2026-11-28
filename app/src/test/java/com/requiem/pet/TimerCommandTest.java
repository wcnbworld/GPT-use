package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class TimerCommandTest {
    @Test public void spokenHalfUnitsUseLocalTimerRoute(){
        for(String s:new String[]{"计时两分半","计时两分钟半","倒计时2分半","请帮我计时两分半。"}){
            assertEquals(s,LocalCommand.Kind.TIMER,LocalCommand.classify(s));
            assertEquals(s,150000,TimerCommand.parse(s).millis);
        }
        assertEquals(5400000,TimerCommand.parse("计时一个半小时").millis);
    }
    @Test public void trailingHalfAndCompoundDurations(){
        assertEquals(5400000,TimerCommand.parse("计时一个小时半").millis);
        assertEquals(3750000,TimerCommand.parse("计时一小时两分半").millis);
        assertEquals(30000,TimerCommand.parse("计时半分钟").millis);
        assertEquals(86400000,TimerCommand.parse("计时23小时半30分钟").millis);
        for(String s:new String[]{"计时半分钟半","计时2.5分半","计时两分半半","计时24小时半","计时两分半然后打开微信"}){
            try{TimerCommand.parse(s);fail(s);}catch(IllegalArgumentException expected){}
        }
    }
    @Test public void chineseAndNumericDurations(){
        assertEquals(300000,TimerCommand.parse("请帮我倒计时五分钟。").millis);
        assertEquals(30000,TimerCommand.parse("计时30秒").millis);
        assertEquals(3720000,TimerCommand.parse("启动倒计时1小时2分钟").millis);
        assertEquals(90000,TimerCommand.parse("倒计时1.5分钟").millis);
        assertEquals(1800000,TimerCommand.parse("倒计时半小时").millis);
        assertEquals(1200000,TimerCommand.parse("倒计时二十分钟").millis);
    }
    @Test public void stopAndQuery(){assertEquals("cancel",TimerCommand.parse("取消倒计时").kind);assertEquals("remaining",TimerCommand.parse("倒计时还剩多久").kind);}
    @Test public void conversationDoesNotStartTimer(){for(String s:new String[]{"怎么启动倒计时","我想聊计时器","倒计时有什么用？","你好"})assertFalse(s,TimerCommand.matches(s));assertTrue(TimerCommand.matches("计时三十秒"));}
    @Test public void invalidDurationsAndCompoundRequestsRejected(){for(String s:new String[]{"倒计时0秒","倒计时25小时","倒计时5分钟然后打开微信","倒计时","倒计时1分钟2小时","倒计时1秒2秒"}){try{TimerCommand.parse(s);fail(s);}catch(IllegalArgumentException expected){}}}
    @Test public void stoppingAlarmIsDistinctFromCancelingPendingTimer(){
        for(String s:new String[]{"停止铃声","关闭响铃","请帮我停止铃声。"}){assertTrue(TimerCommand.matches(s));assertEquals("silence",TimerCommand.parse(s).kind);}
        assertEquals("cancel",TimerCommand.parse("取消倒计时").kind);
        assertFalse(TimerCommand.matches("怎么关闭响铃"));
    }
    @Test public void remainingIsRoundedUp(){assertEquals("1分钟1秒",TimerCommand.duration(60001));assertEquals("0秒",TimerCommand.duration(0));}
}
