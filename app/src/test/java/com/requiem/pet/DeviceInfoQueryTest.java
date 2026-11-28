package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class DeviceInfoQueryTest {
    @Test public void localNetworkPowerAndAudioQuestionsAvoidSearchCommands(){
        for(String q:new String[]{"Wi-Fi状态","wifi信号怎么样","现在用的是wifi还是流量","wifi名称","网络通了吗"})assertEquals(q,DeviceInfoQuery.Kind.NETWORK,DeviceInfoQuery.kind(q));
        assertEquals(DeviceInfoQuery.Kind.POWER,DeviceInfoQuery.kind("省电模式开了吗？"));
        assertEquals(DeviceInfoQuery.Kind.AUDIO,DeviceInfoQuery.kind("手机静音了吗？"));
        assertEquals(DeviceInfoQuery.Kind.NONE,DeviceInfoQuery.kind("wifi信号不好怎么办"));
        assertTrue(DeviceInfoQuery.relevant("看看wifi网络和省电模式"));
    }
    @Test public void recognizesDirectVersionAndPhoneQuestions(){
        assertEquals(DeviceInfoQuery.Kind.APP,DeviceInfoQuery.kind("请问，你现在是什么版本？"));
        assertEquals(DeviceInfoQuery.Kind.DEVICE,DeviceInfoQuery.kind("我的手机是什么型号？"));
        assertEquals(DeviceInfoQuery.Kind.SYSTEM,DeviceInfoQuery.kind("安卓版本是多少"));
        assertEquals(DeviceInfoQuery.Kind.BATTERY,DeviceInfoQuery.kind("手机在充电吗？"));
        assertEquals(DeviceInfoQuery.Kind.SCREEN,DeviceInfoQuery.kind("现在是横屏还是竖屏"));
        assertEquals(DeviceInfoQuery.Kind.TIME,DeviceInfoQuery.kind("现在几点了"));
        assertEquals(DeviceInfoQuery.Kind.MEMORY,DeviceInfoQuery.kind("我的手机有多少内存"));
        assertEquals(DeviceInfoQuery.Kind.STORAGE,DeviceInfoQuery.kind("我的手机还有多少空间"));
    }
    @Test public void dateAndBatteryRecognizeNaturalWording(){
        for(String q:new String[]{"今天是什么日期？","日历日期","今天是星期几","今天周几","今天是多少号","现在是几月几号"})assertEquals(q,DeviceInfoQuery.Kind.TIME,DeviceInfoQuery.kind(q));
        for(String q:new String[]{"现在还有多少电？","手机电池还有多少电","手机剩余电量是多少","电池电量"})assertEquals(q,DeviceInfoQuery.Kind.BATTERY,DeviceInfoQuery.kind(q));
        assertTrue(DeviceInfoQuery.relevant("今天星期几，明天几号？"));
    }
    @Test public void adviceAndCommandsAreNotReplacedByDeviceReceipts(){
        for(String q:new String[]{"这个版本升级后会丢失数据吗","打开设置","两分钟后提醒我充电","我的手机型号适合玩什么游戏","帮我搜索最新安卓版本","你好"})assertEquals(q,DeviceInfoQuery.Kind.NONE,DeviceInfoQuery.kind(q));
    }
    @Test public void compoundQuestionsStillRequestCurrentModelContext(){
        assertTrue(DeviceInfoQuery.relevant("结合我的手机型号和电量，适合开多久摄像头？"));
        assertTrue(DeviceInfoQuery.relevant("what android version do I have?"));
        assertFalse(DeviceInfoQuery.relevant("讲个笑话"));
    }
    @Test public void naturalCapabilityQuestionsReturnActualLocalFactsNotBlanketRefusals(){
        assertEquals(DeviceInfoQuery.Kind.BATTERY,DeviceInfoQuery.kind("你能看到我手机还剩多少电吗？"));
        assertEquals(DeviceInfoQuery.Kind.DEVICE,DeviceInfoQuery.kind("你是不是读不了我的手机型号？"));
        assertEquals(DeviceInfoQuery.Kind.NETWORK,DeviceInfoQuery.kind("可以读取本机的Wi-Fi信号吗？"));
        assertEquals(DeviceInfoQuery.Kind.POWER,DeviceInfoQuery.kind("你能判断我的手机温度吗？"));
        assertEquals(DeviceInfoQuery.Kind.APP,DeviceInfoQuery.kind("请帮我查一下，你现在是什么版本呢？"));
    }
    @Test public void combinedQuestionsSelectOnlyRequestedFactsAndAvoidAutomaticSearch(){
        java.util.List<DeviceInfoQuery.Kind> kinds=DeviceInfoQuery.directKinds("你能看到手机电量和Wi-Fi信号吗？");
        assertEquals(2,kinds.size());assertTrue(kinds.contains(DeviceInfoQuery.Kind.BATTERY));assertTrue(kinds.contains(DeviceInfoQuery.Kind.NETWORK));
        assertFalse(WebSearchPolicy.wanted(true,"auto","你能看到手机电量和Wi-Fi信号吗？",false,false,false));
        assertFalse(WebSearchPolicy.wanted(true,"always","手机型号和系统版本是什么？",false,false,false));
        assertTrue(WebSearchPolicy.wanted(true,"auto","为什么Wi-Fi连接很慢？",false,false,false));
        assertEquals(DeviceInfoQuery.Kind.NONE,DeviceInfoQuery.kind("今天几号，有什么节日"));
        assertEquals(DeviceInfoQuery.Kind.NONE,DeviceInfoQuery.kind("手机CPU温度是多少"));
        assertEquals(DeviceInfoQuery.Kind.NONE,DeviceInfoQuery.kind("电量多少，今天新闻有什么"));
    }
    @Test public void naturalFactRoutingDoesNotConsumeActionsAdviceOrUnknownExternalAppFacts(){
        for(String q:new String[]{"手机电量为什么掉得快","把手机音量调高","明天手机电量会剩多少","手机温度正常是多少","微信是什么版本","手机型号有哪些","能帮我搜索最新安卓版本吗","两分钟后提醒我充电","当前手机电量还能撑多久","查看手机存储并清理空间","手机型号是什么下一版什么时候发布"}){
            assertEquals(q,DeviceInfoQuery.Kind.NONE,DeviceInfoQuery.kind(q));assertTrue(q,DeviceInfoQuery.directKinds(q).isEmpty());
        }
    }
}
