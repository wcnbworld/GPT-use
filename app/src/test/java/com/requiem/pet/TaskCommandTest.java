package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
import java.time.*;
public class TaskCommandTest {
    @Test public void halfMinuteSuffixRemindersShareTimerDurationRules(){
        for(String s:new String[]{"两分半后提醒我喝水","提醒我两分钟半后喝水","2分半以后提醒我喝水"}){
            assertEquals(s,LocalCommand.Kind.TASK,LocalCommand.classify(s));
            TaskCommand c=parse(s);assertEquals(s,now+150000,c.due);assertEquals("喝水",c.text);
        }
        assertEquals(now+5400000,parse("一个小时半后提醒我休息").due);
    }
    private final ZoneId zone=ZoneId.of("Asia/Shanghai");
    private final long now=LocalDateTime.of(2026,10,11,10,0).atZone(zone).toInstant().toEpochMilli();
    private TaskCommand parse(String s){return TaskCommand.parse(s,now,zone);}
    @Test public void independentTodosHaveNoAlarm(){TaskCommand c=parse("添加待办买牛奶");assertEquals("买牛奶",c.text);assertEquals(0,c.due);assertEquals("今天要买牛奶",parse("记一下今天要买牛奶。").text);}
    @Test public void relativeSpeechWorksInBothOrders(){assertEquals(now+600000,parse("10分钟后提醒我喝水").due);assertEquals("喝水",parse("提醒我十分钟后喝水").text);assertEquals(now+30000,parse("三十秒后提醒我休息").due);}
    @Test public void tomorrowAndPmAreExplicit(){TaskCommand c=parse("明天下午三点提醒我取快递");assertEquals("取快递",c.text);assertEquals(LocalDateTime.of(2026,10,12,15,0).atZone(zone).toInstant().toEpochMilli(),c.due);}
    @Test public void halfHourAndZeroMinutes(){assertEquals(LocalDateTime.of(2026,10,11,20,30).atZone(zone).toInstant().toEpochMilli(),parse("提醒我今天晚上8点半吃药").due);assertEquals(LocalDateTime.of(2026,10,12,0,0).atZone(zone).toInstant().toEpochMilli(),parse("明天0点00分提醒我睡觉").due);}
    @Test public void unspecifiedPastTimeRollsToTomorrow(){assertEquals(LocalDateTime.of(2026,10,12,9,0).atZone(zone).toInstant().toEpochMilli(),parse("9点提醒我取东西").due);}
    @Test public void malformedOrPastTimesDoNotCreateTasks(){for(String s:new String[]{"今天9点提醒我吃饭","明天25点提醒我取快递","明天下午3点70分提醒我休息","提醒我喝水","添加待办","25小时后提醒我睡觉"}){try{parse(s);fail(s);}catch(IllegalArgumentException expected){}}}
    @Test public void conversationQuestionsNeverBecomeTasks(){for(String s:new String[]{"你好","怎么添加待办","今天提醒我功能怎么用？","我今天要买牛奶"})assertFalse(s,TaskCommand.matches(s));for(String s:new String[]{"添加待办买牛奶","记一下今天要买牛奶","明天下午3点提醒我取快递","提醒我十分钟后喝水"})assertTrue(s,TaskCommand.matches(s));}
    @Test public void daylightSavingsGapIsRejected(){ZoneId z=ZoneId.of("America/New_York");long n=LocalDateTime.of(2026,3,7,10,0).atZone(z).toInstant().toEpochMilli();try{TaskCommand.parse("明天2点30分提醒我起床",n,z);fail();}catch(IllegalArgumentException expected){}}
    @Test public void explicitVoiceNotesAndAlarmsKeepTheirType(){assertTrue(TaskCommand.matches("添加笔记读书心得"));assertEquals("note",parse("添加笔记读书心得").kind);assertEquals("alarm",parse("设置闹钟明天下午3点叫我起床").kind);}
    @Test public void quickRecordCreatesNotesAndPreservesBody(){assertEquals("note",parse("帮我记一下今天买了牛奶").kind);assertEquals("今天买了牛奶",parse("记一下今天买了牛奶").text);assertEquals("为什么\n第二行",parse("记一下为什么\n第二行").text);assertEquals("note",parse("记录一下读书心得").kind);assertEquals("todo",parse("添加待办买牛奶").kind);}
    @Test public void shortReminderCreatesGenericReminder(){for(String s:new String[]{"2分钟后提醒我","提醒我两分钟后","两分钟提醒我","2分钟后提醒","过两分钟提醒我","请帮我2分钟后提醒我"}){assertTrue(s,TaskCommand.matches(s));TaskCommand c=parse(s);assertEquals(s,now+120000,c.due);assertEquals("通用提醒",c.text);}}
    @Test public void relativeVariantsAndCombinedDurations(){assertEquals(now+1800000,parse("半小时后提醒我喝水").due);assertEquals(now+5400000,parse("一个小时三十分钟后提醒我休息").due);assertEquals(now+150000,parse("2.5分钟后提醒我喝水").due);assertEquals(now+300000,parse("五分后叫我休息").due);assertTrue(TaskCommand.matches("半小时后提醒我"));assertEquals(now+30000,parse("30秒钟后提醒我").due);}
    @Test public void clockAndSpeechPunctuationAreRecognized(){assertTrue(TaskCommand.matches("9点提醒我取东西"));assertTrue(TaskCommand.matches("下午三点提醒我取东西"));assertEquals("喝水",parse("两分钟后，提醒我喝水。").text);assertEquals(LocalDateTime.of(2026,10,12,8,15).atZone(zone).toInstant().toEpochMilli(),parse("明天早上八点一刻提醒我").due);}
    @Test public void malformedReminderNeverFallsThroughToChat(){for(String s:new String[]{"提醒我","两分钟好像提醒我","提醒我喝水","2分钟后后提醒我"}){assertTrue(s,TaskCommand.matches(s));try{parse(s);fail(s);}catch(IllegalArgumentException expected){}}assertFalse(TaskCommand.matches("提醒我功能怎么用？"));}
    @Test public void emptyAndTooLongNoteRejected(){for(String s:new String[]{"记一下","添加笔记"+"字".repeat(4001)}){try{parse(s);fail();}catch(IllegalArgumentException expected){}}assertEquals(300,parse("记一下"+"字".repeat(300)).text.length());}
    @Test public void spokenShortReminderPersistsAndDeliversOnce(){TaskCommand command=parse("2分钟后提醒我");TaskBook book=new TaskBook("[]");String id=book.add(command,now).optString("id");TaskBook restored=new TaskBook(book.encoded());assertNull(restored.claim(id,now+119999));assertEquals("通用提醒",restored.claim(id,now+120000).optString("text"));assertNull(restored.claim(id,now+120001));assertNull(new TaskBook(restored.encoded()).claim(id,now+200000));}
}
