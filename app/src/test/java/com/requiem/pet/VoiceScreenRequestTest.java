package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class VoiceScreenRequestTest {
    @Test public void explicitVisualSpeechAttachesWhenTogetherIsOn(){
        for(String q:new String[]{"看看桌面","看看画面","帮我看看当前手机屏幕","看看现在的页面有什么","请看一下我当前这个画面","你看一眼屏幕上的内容","分析这个界面","这张截图是什么内容","描述一下当前页面","看看桌面，然后告诉我有什么","look at my screen","你看看这里","帮我看一下这个"})assertTrue(q,VoiceScreenRequest.attach(true,q));
    }
    @Test public void ordinarySpeechAndCameraOrRemoteImagesDoNotAttach(){
        for(String q:new String[]{"你好","今天过得怎么样","看看天气","看看新闻","看看外面","看看外面的画面","帮我找一张桌面壁纸","看电影","你能联网吗","帮我看看这件商品"})assertFalse(q,VoiceScreenRequest.attach(true,q));
    }
    @Test public void explicitOptOutAndHypotheticalsDoNotUpload(){
        for(String q:new String[]{"不要截图，看看桌面怎么设置","看看桌面，但不用附图","别看我的屏幕","不需要上传画面，聊聊屏幕","如果我说看看桌面会怎样","怎么设置看看画面功能","假如我说看看画面","do not send a screenshot","do not look at my screen"})assertFalse(q,VoiceScreenRequest.attach(true,q));
    }
    @Test public void togetherOffNeverChangesVoiceToScreenshot(){
        for(String q:new String[]{"看看桌面","看看画面","look at my screen",null,""})assertFalse(VoiceScreenRequest.attach(false,q));
        assertFalse(VoiceScreenRequest.attach(true,null));assertFalse(VoiceScreenRequest.attach(true,"   "));
    }
    @Test public void localPhoneCommandsNotesAndRemindersKeepTheirOriginalRoute(){
        for(String q:new String[]{"记一下看看桌面的想法","添加待办看看屏幕","2分钟后提醒我看看画面","返回桌面","打开微信","计时两分半"})assertFalse(q,VoiceScreenRequest.attach(true,q));
    }
}
