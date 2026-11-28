package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class SpeechPlaybackStateTest {
    @Test public void playerEvidenceDistinguishesPreparationPlaybackAndCompletion(){
        SpeechPlaybackState state=new SpeechPlaybackState();
        assertTrue(state.describe().contains("没有桌宠朗读记录"));
        long ticket=state.begin("豆包");
        assertTrue(state.describe().contains("正在准备"));
        state.update(ticket,SpeechPlaybackState.Phase.PLAYING);
        assertTrue(state.describe().contains("已开始播放"));
        state.update(ticket,SpeechPlaybackState.Phase.FINISHED);
        state.update(ticket,SpeechPlaybackState.Phase.STOPPED);
        assertTrue(state.describe().contains("已播完"));
    }

    @Test public void staleCallbacksDoNotOverwriteCurrentAttempt(){
        SpeechPlaybackState state=new SpeechPlaybackState();
        long old=state.begin("豆包");
        long current=state.begin("晓晓");
        state.update(old,SpeechPlaybackState.Phase.FINISHED);
        assertTrue(state.describe().contains("晓晓朗读正在准备"));
        state.update(current,SpeechPlaybackState.Phase.PLAYING);
        state.update(current,SpeechPlaybackState.Phase.FAILED);
        assertTrue(state.describe().contains("开始播放后出错"));
    }

    @Test public void classifiesVoiceAndMediaQuestionsWithoutInterceptingGenericTests(){
        assertTrue(SpeechPlaybackState.testRequest("帮我测试一下朗读。"));
        assertFalse(SpeechPlaybackState.testRequest("测试"));
        assertTrue(SpeechPlaybackState.playbackQuestion("刚才出声了吗？"));
        assertTrue(SpeechPlaybackState.playbackQuestion("刚才有声音吗？"));
        assertFalse(SpeechPlaybackState.playbackQuestion("朗读"));
        assertTrue(SpeechPlaybackState.mediaQuestion("手机现在有没有在播放媒体？"));
        assertTrue(SpeechPlaybackState.mediaQuestion("现在有其他声音吗？"));
        assertFalse(SpeechPlaybackState.mediaQuestion("帮我播放音乐"));
    }
}
