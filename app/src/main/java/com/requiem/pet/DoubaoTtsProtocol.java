package com.requiem.pet;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.Base64;
import java.util.Locale;

/** Request and streaming response formats for the Doubao speech synthesis endpoints. */
final class DoubaoTtsProtocol {
    private static final String SYNTHESIS_URL="https://openspeech.bytedance.com/api/v3/tts/unidirectional";
    static final int SAMPLE_RATE = 24000;
    private static final int MAX_LINE = 1024 * 1024;
    private static final long MAX_AUDIO = 64L * 1024 * 1024;

    interface AudioConsumer { void accept(byte[] pcm) throws IOException; }

    static final class Profile {
        final String speaker,resource;
        final int speed,pitch,volume;

        Profile(String version,String speaker,int speed,int pitch,int volume) {
            this.speaker=speaker;
            switch(version){
                case "preset":resource="seed-tts-2.0";break;
                case "icl1":resource="seed-icl-1.0";break;
                case "icl1-concurr":resource="seed-icl-1.0-concurr";break;
                // ICL V2 and V3 training results use the same 2.0 synthesis resource.
                case "icl2":
                case "icl3":resource="seed-icl-2.0";break;
                default:throw new IllegalArgumentException("请选择有效的豆包音色版本");
            }
            if(speaker==null||!speaker.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,255}"))
                throw new IllegalArgumentException("请填写控制台显示的有效音色 ID");
            if(speed<50||speed>200||volume<50||volume>200||pitch<-12||pitch>12)
                throw new IllegalArgumentException("语速和音量需为 50–200%，音高需为 -12 至 +12 半音");
            this.speed=speed;this.pitch=pitch;this.volume=volume;
        }

        String endpoint(boolean sse){
            return SYNTHESIS_URL+(sse?"/sse":"");
        }
    }

    static final class ServiceException extends IOException {
        final int code;
        final String detail;

        ServiceException(int code,String detail) {
            super(serviceError(code));
            this.code=code;
            this.detail=detail;
        }

        boolean resourceMismatch() {
            String message=detail.toLowerCase(Locale.ROOT);
            return message.contains("mismatch")&&message.contains("resource")&&message.contains("speaker");
        }
    }

    static JSONObject request(String text,Profile profile) throws JSONException {
        JSONObject format=new JSONObject().put("format","pcm").put("sample_rate",SAMPLE_RATE);
        format.put("speech_rate",profile.speed-100).put("loudness_rate",profile.volume-100);
        JSONObject parameters=new JSONObject().put("text",text).put("speaker",profile.speaker).put("audio_params",format);
        if(profile.pitch!=0)parameters.put("additions",new JSONObject()
            .put("post_process",new JSONObject().put("pitch",profile.pitch)).toString());
        return new JSONObject().put("user",new JSONObject().put("uid","requiem-pet")).put("req_params",parameters);
    }

    static void read(Reader source, AudioConsumer audio) throws IOException {
        read(source,true,audio);
    }

    static void read(Reader source,boolean sse,AudioConsumer audio) throws IOException {
        BufferedReader input = new BufferedReader(source);
        long bytes = 0;
        String line;
        while ((line = sse ? boundedLine(input) : boundedObject(input)) != null) {
            String data = sse && line.startsWith("data:") ? line.substring(5).trim() : line.trim();
            if (data.isEmpty()) continue;
            if (!data.startsWith("{") && !line.startsWith("data:")) continue;
            try {
                JSONObject event = new JSONObject(data);
                int code = event.getInt("code");
                if (code == 20000000) {
                    if (bytes == 0) throw new IOException("豆包没有返回可播放的语音");
                    return;
                }
                if (code != 0) throw new ServiceException(code,event.optString("message",""));
                if (event.isNull("data")) continue;
                String encoded = event.optString("data","");
                if (encoded.isEmpty()) continue;
                byte[] pcm = Base64.getDecoder().decode(encoded);
                bytes += pcm.length;
                if (bytes > MAX_AUDIO) throw new IOException("豆包返回的音频过长，已停止朗读");
                audio.accept(pcm);
            } catch (JSONException | IllegalArgumentException invalid) {
                throw new IOException("豆包语音响应格式异常",invalid);
            }
        }
        throw new IOException("豆包语音连接提前结束");
    }

    static String serviceError(int code) {
        if (code == 45000000) return "豆包音色或语音合成 2.0 未授权，请检查火山引擎配置";
        if (code == 40402003) return "文本超过豆包语音合成长度限制";
        if (code == 55000000) return "豆包服务器语音合成失败（55000000）";
        return "豆包语音合成失败（" + code + "）";
    }

    private static String boundedObject(BufferedReader input) throws IOException {
        int first;
        do { first=input.read(); } while (first>=0&&Character.isWhitespace(first));
        if(first<0)return null;
        if(first!='{')throw new IOException("豆包语音响应格式异常");
        StringBuilder value=new StringBuilder().append('{');
        int depth=1;
        boolean inString=false,escaped=false;
        while(depth>0){
            int character=input.read();
            if(character<0)throw new IOException("豆包语音连接提前结束");
            if(value.length()>=MAX_LINE)throw new IOException("豆包语音响应过长");
            value.append((char)character);
            if(escaped){escaped=false;continue;}
            if(inString&&character=='\\'){escaped=true;continue;}
            if(character=='"'){inString=!inString;continue;}
            if(!inString&&character=='{')depth++;
            if(!inString&&character=='}')depth--;
        }
        return value.toString();
    }

    private static String boundedLine(BufferedReader input) throws IOException {
        StringBuilder line = new StringBuilder();
        int character;
        while ((character = input.read()) != -1 && character != '\n') {
            if (line.length() >= MAX_LINE) throw new IOException("豆包语音响应过长");
            line.append((char) character);
        }
        return character == -1 && line.length() == 0 ? null : line.toString().trim();
    }
}
