package com.requiem.pet;

import org.junit.Test;
import java.time.ZoneId;
import static org.junit.Assert.*;

public class LocalCommandTest {
    @Test public void typedAndSpokenCommandsUseTheSameLocalClassification(){
        for(String input:new String[]{"打开微信","请帮我打开支付宝","返回","向上滑动"})assertEquals(input,LocalCommand.Kind.PHONE,LocalCommand.classify(input));
        for(String input:new String[]{"倒计时5分钟","计时30秒","停止铃声"})assertEquals(input,LocalCommand.Kind.TIMER,LocalCommand.classify(input));
        for(String input:new String[]{"设定闹钟明天早上7点","设一个闹钟明天下午3点","2分钟后提醒我喝水","记一下买牛奶"})assertEquals(input,LocalCommand.Kind.TASK,LocalCommand.classify(input));
    }
    @Test public void questionsNeverOpenAppsOrCreateAlarms(){
        for(String input:new String[]{"怎么打开微信？","设置闹钟有什么用？","倒计时能不能暂停？","今天聊什么","你好"})assertEquals(input,LocalCommand.Kind.CHAT,LocalCommand.classify(input));
    }
    @Test public void alarmSynonymsProduceARealAlarmAndBadTimesStayLocalErrors(){
        long now=java.time.Instant.parse("2026-10-12T00:00:00Z").toEpochMilli();
        TaskCommand alarm=TaskCommand.parse("设定闹钟明天早上7点",now,ZoneId.of("Asia/Shanghai"));
        assertEquals("alarm",alarm.kind);assertEquals(java.time.Instant.parse("2026-10-12T23:00:00Z").toEpochMilli(),alarm.due);
        assertEquals(LocalCommand.Kind.TASK,LocalCommand.classify("设定闹钟明天25点"));
        try{TaskCommand.parse("设定闹钟明天25点",now,ZoneId.of("Asia/Shanghai"));fail();}catch(IllegalArgumentException expected){}
        assertEquals(LocalCommand.Kind.PHONE,LocalCommand.classify("点击支付"));
        try{PhoneCommand.parse("点击支付");fail();}catch(IllegalArgumentException expected){}
    }
}
