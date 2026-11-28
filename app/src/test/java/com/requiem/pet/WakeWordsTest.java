package com.requiem.pet;
import org.junit.Test;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;
public class WakeWordsTest {
    Set<String> vocabulary()throws Exception{Set<String> out=new HashSet<>();for(String line:Files.readAllLines(Paths.get("src/main/assets/wake-model/tokens.txt"),StandardCharsets.UTF_8)){int space=line.lastIndexOf(' ');if(space>0)out.add(line.substring(0,space));}return out;}
    @Test public void defaultWordUsesRealPackagedChineseModelTokens()throws Exception{
        assertEquals("n ǐ h ǎo zh uō ch ǒng @你好桌宠\n",WakeWords.grammar(WakeWords.DEFAULT,"nǐ hǎo zhuō chǒng",vocabulary()));
    }
    @Test public void customWordGetsItsOwnLabelAndTokens()throws Exception{
        String custom=WakeWords.grammar("你好小宠","nǐ hǎo xiǎo chǒng",vocabulary());assertTrue(custom.contains("x iǎo"));assertTrue(custom.endsWith("@你好小宠\n"));assertFalse(custom.contains("@你好桌宠"));
    }
    @Test public void combiningAccentMarksNormalizeToPackagedVocabulary()throws Exception{
        String nfd=java.text.Normalizer.normalize("nǐ hǎo zhuō chǒng",java.text.Normalizer.Form.NFD);
        assertEquals(WakeWords.grammar(WakeWords.DEFAULT,"nǐ hǎo zhuō chǒng",vocabulary()),WakeWords.grammar(WakeWords.DEFAULT,nfd,vocabulary()));
    }
    @Test public void unsupportedOrAmbiguousTokenConversionFailsClearly()throws Exception{
        for(String pinyin:new String[]{"ni3 hao3 zhuo1 chong3","nǐ hǎo","nǐ hǎo notsupported chǒng"})try{WakeWords.grammar(WakeWords.DEFAULT,pinyin,vocabulary());fail();}catch(IllegalArgumentException expected){}
    }
    Map<String,String> lexicon()throws Exception{
        Map<String,String> out=new HashMap<>();for(String line:Files.readAllLines(Paths.get("src/main/assets/wake-model/en.phone"),StandardCharsets.UTF_8)){int space=line.indexOf(' ');if(space>0)out.putIfAbsent(line.substring(0,space),line.substring(space+1));}return out;
    }
    @Test public void englishUsesActualPhonesNotLetterNames()throws Exception{
        String rule=WakeWords.mixedGrammar("hello pet",v->{throw new AssertionError();},lexicon(),vocabulary());assertEquals("HH AH0 L OW1 P EH1 T @hello_pet\n",rule);
    }
    @Test public void digitsUseEnglishWhenNoHanAndRemainStableLabel()throws Exception{
        String rule=WakeWords.mixedGrammar("hello 123",v->{throw new AssertionError();},lexicon(),vocabulary());assertTrue(rule.contains("W AH1 N T UW1 TH R IY1"));assertTrue(rule.endsWith("@hello_123\n"));
    }
    @Test public void mixedDigitsUseChineseReadings()throws Exception{
        Map<String,String> readings=new HashMap<>();readings.put("桌宠","zhuō chǒng");readings.put("一","yī");readings.put("二","èr");readings.put("三","sān");
        String rule=WakeWords.mixedGrammar("hello桌宠123",readings::get,lexicon(),vocabulary());assertTrue(rule.endsWith("@hello桌宠123\n"));assertTrue(rule.contains("y ī èr s ān"));
    }
    @Test public void unknownEnglishRejectedRatherThanPretendingSupported()throws Exception{
        try{WakeWords.mixedGrammar("zzzznonword",v->v,lexicon(),vocabulary());fail();}catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("离线读音库"));}
    }
    @Test public void normalizedFormsAndInjectionBounds(){
        assertEquals("Hello 123",WakeWords.validate(" Ｈｅｌｌｏ １２３ "));assertEquals("hello pet",WakeWords.validate("hello   pet"));assertEquals("hello_pet",WakeWords.label("hello pet"));
        for(String word:new String[]{"a","1","hello@pet","hello\npet","hello_pet",String.join("",Collections.nCopies(33,"a"))})try{WakeWords.validate(word);fail(word);}catch(IllegalArgumentException expected){}
    }
    @Test public void wordBoundsRejectGrammarInjectionAndNonChinese(){
        assertEquals("你好桌宠",WakeWords.validate(" 你好桌宠 "));assertEquals("你好我家的小桌宠",WakeWords.validate("你好我家的小桌宠"));
        for(String invalid:new String[]{"","宠","你好我的可爱小桌宠","hello@","你好123!","你好\t桌宠","你好\n@hello"})try{WakeWords.validate(invalid);fail(invalid);}catch(IllegalArgumentException expected){}
    }
}
