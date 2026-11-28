package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class VoiceSubmissionTest {
    @Test public void finalRecognitionSendsExactlyOnceEvenWithRepeatedCallbacks(){VoiceSubmission turn=new VoiceSubmission();assertEquals("你好",turn.accept(" 你好 "));assertEquals("",turn.accept("你好"));assertEquals("",turn.accept("另一条识别结果"));}
    @Test public void EmptyOrMissingRecognitionDoesNotSendAMessage(){VoiceSubmission turn=new VoiceSubmission();assertEquals("",turn.accept(null));assertEquals("",turn.accept("  "));assertEquals("有效识别",turn.accept("有效识别"));}
    @Test public void canceledRecordingRejectsLateProviderResults(){VoiceSubmission turn=new VoiceSubmission();turn.cancel();assertEquals("",turn.accept("停止后才到达的文字"));}
}
