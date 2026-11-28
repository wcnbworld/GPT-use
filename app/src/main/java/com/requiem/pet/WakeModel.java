package com.requiem.pet;
import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.util.*;
/** Audio is fed only to this offline model; no network, file recording or speech-service fallback. */
final class WakeModel implements AutoCloseable {
    private KeywordSpotter engine;
    private OnlineStream stream;
    private String grammar;
    private java.io.File keywords;
    private final float[] reusable=new float[1600];
    static Set<String> vocabulary(Context context)throws IOException{
        Set<String> tokens=new HashSet<>();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(context.getAssets().open("wake-model/tokens.txt"),java.nio.charset.StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){int split=line.lastIndexOf(' ');if(split>0)tokens.add(line.substring(0,split));}}
        return tokens;
    }
    @android.annotation.TargetApi(29)
    static String compile(Context context,String phrase)throws IOException{
        if(android.os.Build.VERSION.SDK_INT<29)throw new IllegalArgumentException("本地语音唤醒需要Android 10及以上；长按语音仍可使用");
        String word=WakeWords.validate(phrase);
        java.util.Map<String,String> lexicon=new java.util.HashMap<>();
        Set<String> needed=new HashSet<>(Arrays.asList("ZERO","ONE","TWO","THREE","FOUR","FIVE","SIX","SEVEN","EIGHT","NINE"));
        java.util.regex.Matcher words=java.util.regex.Pattern.compile("[A-Za-z]+").matcher(word);while(words.find())needed.add(words.group().toUpperCase(Locale.ROOT));
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(context.getAssets().open("wake-model/en.phone"),java.nio.charset.StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){int split=line.indexOf(' ');if(split>0){String key=line.substring(0,split);if(needed.contains(key))lexicon.putIfAbsent(key,line.substring(split+1));}}}
        android.icu.text.Transliterator converter=android.icu.text.Transliterator.getInstance("Han-Latin");
        return WakeWords.mixedGrammar(word,converter::transliterate,lexicon,vocabulary(context));
    }
    private static final java.util.Map<String,String> MODEL_HASHES=new java.util.LinkedHashMap<>();
    static {
        MODEL_HASHES.put("encoder.int8.onnx","408bbd740838c42d5bf6d1c5b80b3c88b616c7860b92d980328b5b068c76ae48");
        MODEL_HASHES.put("decoder.onnx","63a22dd60f40fff082ac3e09afa507f6787da36df76ded2fbe145fa233e22c21");
        MODEL_HASHES.put("joiner.int8.onnx","190d4067b4cc20b72a42a1916e69d92052000fb7051a427ebb1bc72a69207dc1");
        MODEL_HASHES.put("tokens.txt","2d3f32311f9b692b964da3c90e830258d3e78e013cb0c992dbfb15cd5a1a71b0");
    }
    private static String hash(File file)throws IOException{
        try{java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buffer=new byte[32768];int n;while((n=in.read(buffer))!=-1)digest.update(buffer,0,n);}StringBuilder out=new StringBuilder();for(byte b:digest.digest())out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();}
        catch(java.security.NoSuchAlgorithmException impossible){throw new IOException("模型校验不可用",impossible);}
    }
    private static File prepare(Context context)throws IOException{
        File folder=new File(context.getNoBackupFilesDir(),"wake-model-zh-en-2025-12-20");if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("无法准备本地唤醒模型");
        for(java.util.Map.Entry<String,String> item:MODEL_HASHES.entrySet()){
            File target=new File(folder,item.getKey());if(target.isFile()&&hash(target).equals(item.getValue()))continue;
            File temporary=File.createTempFile("wake-model-",".tmp",folder);
            try{
                try(InputStream in=context.getAssets().open("wake-model/"+item.getKey());OutputStream out=new FileOutputStream(temporary)){byte[] buffer=new byte[32768];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);}
                if(!hash(temporary).equals(item.getValue()))throw new IOException("本地唤醒模型校验失败");
                java.nio.file.Files.move(temporary.toPath(),target.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }finally{temporary.delete();}
        }
        return folder;
    }
    WakeModel(Context context,String grammar,String sensitivity)throws IOException{
        this.grammar=grammar;File folder=prepare(context);
        KeywordSpotterConfig config=new KeywordSpotterConfig();
        config.getFeatConfig().setSampleRate(16000);config.getFeatConfig().setFeatureDim(80);
        OnlineModelConfig model=config.getModelConfig();model.setNumThreads(1);model.setDebug(false);model.setProvider("cpu");model.setModelType("zipformer2");model.setTokens(new File(folder,"tokens.txt").getAbsolutePath());
        model.getTransducer().setEncoder(new File(folder,"encoder.int8.onnx").getAbsolutePath());model.getTransducer().setDecoder(new File(folder,"decoder.onnx").getAbsolutePath());model.getTransducer().setJoiner(new File(folder,"joiner.int8.onnx").getAbsolutePath());
        keywords=File.createTempFile("keywords-",".txt",folder);java.nio.file.Files.write(keywords.toPath(),grammar.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        WakeSensitivity tuning=WakeSensitivity.of(sensitivity);
        config.setKeywordsFile(keywords.getAbsolutePath());config.setKeywordsScore(tuning.score);config.setKeywordsThreshold(tuning.threshold);config.setNumTrailingBlanks(tuning.trailingBlanks);
        try{engine=new KeywordSpotter(null,config);stream=engine.createStream("");}catch(RuntimeException|LinkageError failure){close();throw failure;}
    }
    String feed(short[] pcm,int length){
        float[] samples=length==reusable.length?reusable:new float[length];for(int i=0;i<length;i++)samples[i]=pcm[i]/32768f;
        stream.acceptWaveform(samples,16000);boolean decoded=false;while(engine.isReady(stream)){engine.decode(stream);decoded=true;}
        return decoded?engine.getResult(stream).getKeyword():"";
    }
    void reset(){if(engine!=null&&stream!=null){stream.release();stream=engine.createStream("");}}
    @Override public void close(){if(stream!=null){stream.release();stream=null;}if(engine!=null){engine.release();engine=null;}if(keywords!=null){keywords.delete();keywords=null;}}
}
