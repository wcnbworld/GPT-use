package com.requiem.pet;
import java.text.Normalizer;
import java.util.*;
/** Strict offline bilingual pronunciation grammar; digits read individually in the phrase language. */
final class WakeWords {
    static final String DEFAULT="你好桌宠";
    static String validate(String word){
        String value=word==null?"":Normalizer.normalize(word,Normalizer.Form.NFKC).trim().replaceAll(" +"," ");
        long count=value.codePoints().filter(c->c!=' ').count();
        if(count<2||count>32||value.codePoints().anyMatch(c->c!=' '&&!(c>='A'&&c<='Z'||c>='a'&&c<='z'||c>='0'&&c<='9'||Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN)))throw new IllegalArgumentException("唤醒词支持汉字、英文和数字，共2–32字；英文单词可用空格分隔");
        if(value.codePoints().filter(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN).count()>8)throw new IllegalArgumentException("唤醒词最多包含8个汉字，推荐简短词组");
        return value;
    }
    static String label(String word){return validate(word).replace(' ','_');}
    static String mixedGrammar(String raw,java.util.function.Function<String,String> chinese,Map<String,String> lexicon,Set<String> vocabulary){
        String word=validate(raw);boolean hasHan=word.codePoints().anyMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN);
        List<String> tokens=new ArrayList<>();
        java.util.regex.Matcher parts=java.util.regex.Pattern.compile("[A-Za-z]+|[0-9]|[\\p{IsHan}]+").matcher(word);
        String[] enDigits={"ZERO","ONE","TWO","THREE","FOUR","FIVE","SIX","SEVEN","EIGHT","NINE"};
        String[] zhDigits={"零","一","二","三","四","五","六","七","八","九"};
        while(parts.find()){
            String part=parts.group();
            if(part.matches("[0-9]"))part=hasHan?zhDigits[part.charAt(0)-'0']:enDigits[part.charAt(0)-'0'];
            if(Character.UnicodeScript.of(part.codePointAt(0))==Character.UnicodeScript.HAN){
                String rule=grammar(part,chinese.apply(part),vocabulary);tokens.addAll(Arrays.asList(rule.substring(0,rule.indexOf(" @")).split(" ")));
            }else{
                String key=part.toUpperCase(Locale.ROOT);String phones=key.equals("A")?"EY1":key.equals("I")?"AY1":lexicon.get(key);
                if(phones==null)throw new IllegalArgumentException("英文词暂不在离线读音库："+part+"；请换用常见单词或用空格分开字母");
                tokens.addAll(Arrays.asList(phones.trim().split("\\s+")));
            }
        }
        if(tokens.size()<2||tokens.size()>96||tokens.stream().anyMatch(t->!vocabulary.contains(t)))throw new IllegalArgumentException("唤醒词读音过长或模型不支持，请换一个简短词组");
        return String.join(" ",tokens)+" @"+label(word)+"\n";
    }
    static String grammar(String word,String pinyin,Set<String> vocabulary){
        String normalized=Normalizer.normalize(pinyin.trim().toLowerCase(Locale.ROOT),Normalizer.Form.NFC);
        String[] syllables=normalized.split("\\s+");if(syllables.length!=word.codePointCount(0,word.length()))throw new IllegalArgumentException("这个唤醒词暂时无法转换，请换用常见汉字");
        List<String> tokens=new ArrayList<>();
        for(String syllable:syllables){
            String initial="";
            for(String candidate:new String[]{"zh","ch","sh","b","p","m","f","d","t","n","l","g","k","h","j","q","x","r","z","c","s","y","w"})if(syllable.startsWith(candidate)){initial=candidate;break;}
            if(!initial.isEmpty())tokens.add(initial);
            String tail=syllable.substring(initial.length());if(!tail.isEmpty())tokens.add(tail);
        }
        if(tokens.isEmpty()||tokens.stream().anyMatch(token->!vocabulary.contains(token)))throw new IllegalArgumentException("模型暂不支持这个读音，请换一个唤醒词");
        return String.join(" ",tokens)+" @"+word+"\n";
    }
}
