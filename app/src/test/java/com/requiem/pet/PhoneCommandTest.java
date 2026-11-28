package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class PhoneCommandTest {
    @Test public void voiceAndTextNavigationUseSingleStepAllowlist(){
        assertEquals("open",PhoneCommand.parse("请帮我打开微信。").kind);
        assertEquals("微信",PhoneCommand.parse("请帮我打开微信。").argument);
        assertEquals("recents",PhoneCommand.parse("打开最近任务").kind);
        assertEquals("home",PhoneCommand.parse("回到桌面").kind);
        assertEquals("back",PhoneCommand.parse("返回上一页").kind);
        assertEquals("left",PhoneCommand.parse("向左滑动").argument);
        assertEquals("up",PhoneCommand.parse("上滑").argument);
    }
    @Test public void floatingSpeechRoutesSupportedCommandsWithoutMistakingQuestionsForActions(){
        for(String text:new String[]{"打开微信","请帮我启动微信。","返回","回到桌面","往上滑动","点击搜索","点击发送"})assertTrue(text,PhoneCommand.looksLikeVoiceCommand(text));
        for(String text:new String[]{"你好","我今天打开微信看了消息","打开微信有什么用？","如何返回上一页","最近任务是什么"})assertFalse(text,PhoneCommand.looksLikeVoiceCommand(text));
    }
    @Test public void taskRemovalRoutesBothInputPathsAndKeepsQuestionsAsChat(){
        for(String text:new String[]{"关闭当前应用","移除最近任务卡片","请帮我关闭微信。","移除微信的最近任务卡片"}){
            assertTrue(PhoneCommand.looksLikeVoiceCommand(text));assertEquals("remove_task",PhoneCommand.parse(text).kind);assertEquals(LocalCommand.Kind.PHONE,LocalCommand.classify(text));
        }
        assertEquals("",PhoneCommand.parse("关闭当前应用").argument);
        assertEquals("微信",PhoneCommand.parse("移除微信的最近任务卡片").argument);
        assertFalse(PhoneCommand.looksLikeVoiceCommand("关闭微信会停止后台吗？"));
        for(String text:new String[]{"关闭所有应用","关闭微信然后打开支付宝","关闭后台"}){try{PhoneCommand.parse(text);fail(text);}catch(IllegalArgumentException expected){}}
    }
    @Test public void systemAudioAndSettingsWorkThroughBothChatRoutes(){
        for(String q:new String[]{"帮我设置静音","把手机调成静音","取消静音","设置振动模式","把音量调小一点","打开蓝牙设置","关闭蓝牙","打开WiFi设置","打开亮度设置","打开系统设置","关闭勿扰模式","打开省电模式"})assertEquals(q,LocalCommand.Kind.PHONE,LocalCommand.classify(q));
        assertEquals("ringer",PhoneCommand.parse("帮我设置静音").kind);assertEquals("silent",PhoneCommand.parse("帮我设置静音").argument);
        assertEquals("settings",PhoneCommand.parse("关闭蓝牙").kind);assertEquals("bluetooth",PhoneCommand.parse("关闭蓝牙").argument);
        assertEquals("dnd",PhoneCommand.parse("关闭勿扰模式").argument);
        for(String q:new String[]{"怎么设置静音","我昨天把手机调成静音了","打开蓝牙有什么用？","关闭微信会停止后台吗？"})assertEquals(q,LocalCommand.Kind.CHAT,LocalCommand.classify(q));
    }
    @Test public void colloquialClosingStillRemovesOnlyOneTask(){
        assertEquals("微信",PhoneCommand.parse("帮我把微信关掉").argument);assertEquals("remove_task",PhoneCommand.parse("退出淘宝").kind);
        assertEquals("",PhoneCommand.parse("把这个应用关掉").argument);assertEquals(LocalCommand.Kind.PHONE,LocalCommand.classify("把微信关掉"));
        try{PhoneCommand.parse("把所有应用关掉");fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void clickMustHaveSpecificLiteralLabel(){assertEquals("搜索",PhoneCommand.parse("点击“搜索”").argument);}
    @Test public void unsupportedAndMultiStepRequestsNeverBecomeActions(){
        String[] invalid={"","帮我聊天","发送消息给妈妈","打开微信然后打开支付宝","点击","点击发送","点击删除","点击确认付款","点击允许",new String(new char[121]).replace('\0','字')};
        for(String value:invalid){try{PhoneCommand.parse(value);fail(value);}catch(IllegalArgumentException expected){}}
    }
    @Test public void swipesStayOnScreenInPortraitAndLandscape(){
        for(float[] size:new float[][]{{1080,2400},{2400,1080}})for(String direction:new String[]{"up","down","left","right"}){
            float[] points=PhoneSwipe.points(direction,size[0],size[1]);for(int i=0;i<4;i++)assertTrue(points[i]>0&&points[i]<(i%2==0?size[0]:size[1]));
            assertTrue(points[0]!=points[2]||points[1]!=points[3]);
            if(direction.equals("up"))assertTrue(points[1]>points[3]);if(direction.equals("left"))assertTrue(points[0]>points[2]);
        }
    }
}
