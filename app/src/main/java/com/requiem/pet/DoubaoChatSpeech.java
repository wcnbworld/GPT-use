package com.requiem.pet;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.SystemClock;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

/** One finalized chat reply sent as a whole. Incoming PCM plays as it arrives. */
final class DoubaoChatSpeech {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> new Thread(task,"DoubaoChatSpeech"));
    private static final ExecutorService DISCONNECT = Executors.newSingleThreadExecutor(task -> new Thread(task,"DoubaoSpeechCancel"));
    private static final int WRITE_SAMPLES = 1024;
    private volatile boolean cancelled;
    private volatile HttpsURLConnection connection;
    private AudioTrack track;
    private int pendingByte = -1;
    private long written;
    private String logId = "";

    interface Listener {
        void started();
        void retrying();
        void finished(String error);
    }

    static DoubaoChatSpeech start(Context context,String text,Handler main,Listener listener) {
        DoubaoChatSpeech job = new DoubaoChatSpeech();
        Context app = context.getApplicationContext();
        WORKER.execute(() -> job.run(app,text,main,listener));
        return job;
    }

    void cancel() {
        cancelled = true;
        HttpsURLConnection active = connection;
        if (active != null) DISCONNECT.execute(active::disconnect);
    }

    private void run(Context context,String text,Handler main,Listener listener) {
        if (cancelled) return;
        String error = "",key="";
        try {
            DoubaoVoiceSettings settings = new DoubaoVoiceSettings(context);
            key = settings.key();
            if (key.isEmpty()) throw new IOException("请先在语音播报中保存豆包语音 API Key");
            if (text.contains(key)) throw new IOException("朗读文本含已保存的 API Key，本次未发送");
            try {
                AiController.get(context).validateSharedSource(text);
            } catch (IllegalArgumentException unsafe) {
                throw new IOException("朗读文本未通过本机密钥检查，本次未发送");
            }
            DoubaoTtsProtocol.Profile profile=settings.profile();
            byte[] body = DoubaoTtsProtocol.request(text,profile).toString().getBytes(StandardCharsets.UTF_8);
            try {
                request(body,key,profile,true,main,listener);
            } catch (DoubaoTtsProtocol.ServiceException failure) {
                if (failure.code != 55000000 || failure.resourceMismatch() || track != null || pendingByte >= 0 || cancelled)
                    throw describe(failure,key,text);
                main.post(() -> { if (!cancelled) listener.retrying(); });
                try {
                    request(body,key,profile,false,main,listener);
                } catch (DoubaoTtsProtocol.ServiceException retryFailure) {
                    throw describe(retryFailure,key,text);
                }
            }
            if (written == 0 || pendingByte >= 0) throw new IOException("豆包返回的音频不完整");
            drain();
        } catch (IllegalArgumentException invalid) {
            error=invalid.getMessage();
        } catch (SocketTimeoutException timeout) {
            error = "豆包语音超时，请检查网络后重试";
        } catch (IOException failure) {
            String message = failure.getMessage();
            error = message != null && message.matches("(?s).*[一-鿿].*") ? message : "豆包语音连接失败，请检查网络";
        } catch (Exception failure) {
            error = "豆包语音暂不可用，请检查已保存的 API Key 和媒体输出";
        } finally {
            if (track != null) {
                try { track.pause(); track.flush(); } catch (RuntimeException ignored) {}
                track.release();
            }
        }
        String result = error.isEmpty() || logId.isEmpty() ? error : error + " · 日志 ID " + logId;
        main.post(() -> { if (!cancelled) listener.finished(result); });
    }

    private void request(byte[] body,String key,DoubaoTtsProtocol.Profile profile,boolean sse,Handler main,Listener listener) throws IOException {
        HttpsURLConnection request = (HttpsURLConnection)new URL(profile.endpoint(sse)).openConnection();
        connection = request;
        try {
            if (cancelled) return;
            request.setConnectTimeout(12000);
            request.setReadTimeout(20000);
            request.setRequestMethod("POST");
            request.setInstanceFollowRedirects(false);
            request.setDoOutput(true);
            request.setRequestProperty("Content-Type","application/json; charset=utf-8");
            request.setRequestProperty("Accept",sse?"text/event-stream":"application/json");
            request.setRequestProperty("X-Api-Key",key);
            request.setRequestProperty("X-Api-Resource-Id",profile.resource);
            request.setRequestProperty("X-Api-Request-Id",UUID.randomUUID().toString());
            request.setFixedLengthStreamingMode(body.length);
            try (OutputStream output = request.getOutputStream()) {
                output.write(body);
            }
            int status = request.getResponseCode();
            String id = request.getHeaderField("X-Tt-Logid");
            if(validLogId(id))logId=id;
            if (status == 401 || status == 403) throw new IOException("豆包语音未授权，请检查语音 API Key 和对应版本的服务");
            if (status == 429) throw new IOException("豆包语音请求超限，请稍后再试");
            if (status != 200) throw new IOException("豆包语音连接失败（HTTP " + status + "）");
            try (InputStreamReader source = new InputStreamReader(request.getInputStream(),StandardCharsets.UTF_8)) {
                DoubaoTtsProtocol.read(source,sse,pcm -> write(pcm,main,listener));
            }
        } finally {
            connection = null;
            request.disconnect();
        }
    }

    private static boolean validLogId(String id){
        return id!=null&&id.matches("[A-Za-z0-9_-]{8,80}");
    }

    private static IOException describe(DoubaoTtsProtocol.ServiceException failure,String key,String text) {
        String message=failure.resourceMismatch()?"豆包音色与语音合成资源不匹配（"+failure.code+"）":failure.getMessage();
        return new IOException(withDetail(message,failure.detail,key,text));
    }

    private static String withDetail(String message,String raw,String key,String text){
        String cleaned=key.isEmpty()?raw:raw.replace(key,"[密钥]");
        String detail=VoiceText.draft(cleaned.replace(text,"[朗读文本]").replaceAll("[\\p{Cntrl}\\p{Cf}]", " "));
        if(detail.length()>140){
            int end=Character.isHighSurrogate(detail.charAt(139))?139:140;
            detail=detail.substring(0,end)+"…";
        }
        return detail.isEmpty()?message:message+" · "+detail;
    }

    private void write(byte[] pcm,Handler main,Listener listener) throws IOException {
        if (cancelled) throw new IOException("朗读已停止");
        int index = 0;
        short[] samples = new short[(pcm.length + (pendingByte < 0 ? 0 : 1))/2];
        int offset = 0;
        if (pendingByte >= 0 && pcm.length > 0) {
            samples[offset++] = (short)(pendingByte | pcm[index++] << 8);
            pendingByte = -1;
        }
        while (index + 1 < pcm.length) {
            samples[offset++] = (short)((pcm[index] & 255) | pcm[index + 1] << 8);
            index += 2;
        }
        if (index < pcm.length) pendingByte = pcm[index] & 255;
        if (offset == 0) return;
        if (track == null) {
            int minBuffer = AudioTrack.getMinBufferSize(DoubaoTtsProtocol.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if (minBuffer <= 0) throw new IOException("系统无法准备媒体音频输出");
            track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(DoubaoTtsProtocol.SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(Math.max(minBuffer,WRITE_SAMPLES * Short.BYTES * 2)).build();
            track.play();
        }
        int position = 0;
        long deadline = SystemClock.elapsedRealtime() + 3000;
        while (position < offset && !cancelled) {
            int count = track.write(samples,position,Math.min(WRITE_SAMPLES,offset-position),AudioTrack.WRITE_NON_BLOCKING);
            if (count < 0 || count == 0 && SystemClock.elapsedRealtime() >= deadline)
                throw new IOException("豆包朗读播放失败，请检查媒体输出");
            if (count == 0) {
                SystemClock.sleep(8);
                continue;
            }
            SpeechMouthLevel.pushPcm16(samples, position, count);
            if (written == 0) main.post(() -> { if (!cancelled) listener.started(); });
            written += count;
            position += count;
            deadline = SystemClock.elapsedRealtime() + 3000;
        }
    }

    private void drain() throws IOException {
        long deadline = SystemClock.elapsedRealtime() + 3000;
        SpeechMouthLevel.clear();
        while (!cancelled && Integer.toUnsignedLong(track.getPlaybackHeadPosition()) < written) {
            if (SystemClock.elapsedRealtime() >= deadline) throw new IOException("豆包朗读播放超时");
            SystemClock.sleep(15);
        }
    }
}
