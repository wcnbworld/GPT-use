package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class VoiceTextTest {
    @Test public void recognitionStaysEditableTextNotAnExecutedCommand(){assertEquals("打开微信",VoiceText.draft("  打开微信  "));assertEquals("",VoiceText.draft(null));}
    @Test public void chatBoundDoesNotSplitAnEmoji(){String text=new String(new char[1999]).replace('\0','字')+"😀";assertEquals(1999,VoiceText.draft(text).length());}
    @Test public void speakingRemovesCodeUrlsAndFormattingButKeepsUsefulWords(){String spoken=VoiceText.spoken("## 建议\n**你好** [天气](https://example.com)\n```java\nsecretCode();\n```\nhttps://example.com/test");assertTrue(spoken.contains("建议"));assertTrue(spoken.contains("你好 天气"));assertTrue(spoken.contains("代码内容请查看对话"));assertFalse(spoken.contains("secretCode"));assertFalse(spoken.contains("https://"));}
    @Test public void speechStaysBelowEngineLimit(){String text=new String(new char[5000]).replace('\0','字');assertEquals(3900,VoiceText.spoken(text).length());assertEquals("",VoiceText.spoken(null));}
    @Test public void offlineSpeechStartsAtASentenceBoundaryWhenPossible(){
        String opening="你好，我是晓晓。";
        String text=opening+"这是一段还会继续很久的桌宠回复，后面的内容应该留到下一段合成。";
        assertEquals(opening.length(),VoiceText.offlineSectionEnd(text,0,24));
        assertEquals(text.length(),VoiceText.offlineSectionEnd(text,opening.length(),80));
    }
    @Test public void offlineSpeechLimitsAnUnpunctuatedOpeningWithoutSplittingEmoji(){
        String text="字".repeat(23)+"😀"+"字".repeat(60);
        assertEquals(25,VoiceText.offlineSectionEnd(text,0,24));
    }
    @Test public void streamingOnlyOffersCompleteSentences(){
        String first="你好，我是晓晓。";
        String partial=first+"下一句还没说完";
        assertEquals(first.length(),VoiceText.stableSpeechEnd(partial,0));
        assertEquals(first.length(),VoiceText.stableSpeechEnd(partial,first.length()));
        assertEquals(partial.length()+1,VoiceText.stableSpeechEnd(partial+"。",first.length()));
        assertEquals(0,VoiceText.stableSpeechEnd("Version 1.2",0));
    }
    @Test public void streamingWaitsForMarkdownAndLinks(){
        String first="这是第一句。";
        assertEquals(first.length(),VoiceText.stableSpeechEnd(first+"[链接。",0));
        assertEquals(first.length(),VoiceText.stableSpeechEnd(first+"https://test.example。",0));
        assertEquals(first.length(),VoiceText.stableSpeechEnd(first+"```内含句号。",0));
        assertEquals(0,VoiceText.stableSpeechEnd("{\"reply\":\"你好。",0));
        assertFalse(VoiceText.spoken(first+"```secretCode();").contains("secretCode"));
    }
    @Test public void naturalModePreservesAHundredCharacterSentence(){
        String text="字".repeat(99)+"。";
        assertEquals(text.length(),VoiceText.naturalSpeechEnd(text,0,108));
    }
    @Test public void naturalModeUsesAClauseBreakForLongSentences(){
        String clause="字".repeat(70)+"，";
        String text=clause+"字".repeat(34)+"1,000"+ "字".repeat(30);
        assertEquals(clause.length(),VoiceText.naturalSpeechEnd(text,0,108));
    }
    @Test public void naturalModePrefersASentenceBreakOverALaterComma(){
        String sentence="字".repeat(70)+"。";
        String text=sentence+"字".repeat(20)+"，"+"字".repeat(40);
        assertEquals(sentence.length(),VoiceText.naturalSpeechEnd(text,0,108));
    }
    @Test public void streamingAndNaturalKeepClosingQuotesAndEllipsesTogether(){
        String q="她说：“你好呀。”下一句";
        assertEquals("她说：“你好呀。”".length(),VoiceText.stableSpeechEnd(q,0));
        assertEquals(0,VoiceText.stableSpeechEnd("等等... 还没说完",0));
        String ell="字".repeat(60)+"..."+"字".repeat(60);
        assertEquals(63,VoiceText.naturalSpeechEnd(ell,0,108));
    }
}
