package com.requiem.pet;

import android.app.ActivityManager;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.res.AssetManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;

import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Produces bounded audio sections ahead of playback. All model operations use one worker. */
final class OfflineChatSpeech {
    private static final String ASSETS = "tts-xiaoya/";
    private static final long KOKORO_IDLE_SECONDS = 45;
    private static final ScheduledThreadPoolExecutor SYNTHESIS = new ScheduledThreadPoolExecutor(1,
        task -> new Thread(task, "OfflineChatSynthesis"));
    private static final ExecutorService PLAYBACK = Executors.newSingleThreadExecutor(
        task -> new Thread(task, "OfflineChatPlayback"));
    static {
        SYNTHESIS.setRemoveOnCancelPolicy(true);
    }

    // Accessed only on the synthesis thread.
    private static OfflineTts cachedKokoro;
    private static ScheduledFuture<?> idleRelease;
    private static final int SECTION_LENGTH = 80;
    private static final int KOKORO_SECTION_LENGTH = 36;
    private static final int KOKORO_FIRST_SECTION_LENGTH = 18;
    private static final int KOKORO_NATURAL_SECTION_LENGTH = 108;
    private static final int WRITE_FRAMES = 1024;
    private static final int SMOOTH_BUFFER_SECONDS = 6;
    private static final long SMOOTH_BUFFER_WAIT_MS = 8000;
    private static final int SMOOTH_BUFFER_SECTIONS = 3;

    private final ArrayBlockingQueue<float[]> sections = new ArrayBlockingQueue<>(3);
    private final LinkedBlockingQueue<String> textSections = new LinkedBlockingQueue<>();
    private volatile boolean inputDone;
    private volatile boolean cancelled;
    private volatile boolean playbackFailed;
    private volatile boolean synthesisDone;
    // Published via the section queue and synthesisDone, respectively.
    private int sampleRate;
    private String synthesisError = "";

    interface Listener {
        void started();
        void finished(String error);
    }

    static OfflineChatSpeech start(Context context, boolean kokoro, boolean smooth, String text, Handler main, Listener listener) {
        OfflineChatSpeech job = new OfflineChatSpeech();
        job.append(text);
        job.finishInput();
        job.launch(context, kokoro, smooth, main, listener);
        return job;
    }

    static OfflineChatSpeech stream(Context context, boolean smooth, String first, Handler main, Listener listener) {
        OfflineChatSpeech job = new OfflineChatSpeech();
        job.append(first);
        job.launch(context, true, smooth, main, listener);
        return job;
    }

    private void launch(Context context, boolean kokoro, boolean smooth, Handler main, Listener listener) {
        Context app = context.getApplicationContext();
        SYNTHESIS.execute(() -> synthesize(app, kokoro, smooth));
        PLAYBACK.execute(() -> play(kokoro, smooth, main, listener));
    }

    void append(String text) {
        if (!cancelled && !inputDone && !text.isEmpty()) textSections.offer(text);
    }

    void finishInput() {
        inputDone = true;
    }

    void cancel() {
        cancelled = true;
    }

    static void warmKokoro(Context context) {
        if (!KokoroVoicePack.installed(context)) return;
        Context app = context.getApplicationContext();
        SYNTHESIS.execute(() -> {
            if (!canKeepKokoro(app)) return;
            try {
                if (cachedKokoro == null) cachedKokoro = openKokoro(app);
                scheduleKokoroRelease();
            } catch (RuntimeException | LinkageError failure) {
                Log.w("OfflineChatSpeech", "Unable to prepare Kokoro", failure);
                dropCachedKokoro();
            }
        });
    }

    static void releaseIdleModel() {
        SYNTHESIS.execute(OfflineChatSpeech::dropCachedKokoro);
    }

    static void releaseIdleModel(Runnable released) {
        SYNTHESIS.execute(() -> {
            dropCachedKokoro();
            released.run();
        });
    }

    static void trimMemory(int level) {
        if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
            || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
            || level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) releaseIdleModel();
    }

    private static boolean canKeepKokoro(Context context) {
        ActivityManager manager = context.getSystemService(ActivityManager.class);
        if (manager == null || manager.isLowRamDevice()) return false;
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(info);
        return !info.lowMemory;
    }

    private static void scheduleKokoroRelease() {
        if (idleRelease != null) idleRelease.cancel(false);
        idleRelease = SYNTHESIS.schedule(OfflineChatSpeech::dropCachedKokoro,
            KOKORO_IDLE_SECONDS, TimeUnit.SECONDS);
    }

    private static void dropCachedKokoro() {
        if (idleRelease != null) {
            idleRelease.cancel(false);
            idleRelease = null;
        }
        OfflineTts old = cachedKokoro;
        cachedKokoro = null;
        releaseModel(old);
    }

    private static void releaseModel(OfflineTts model) {
        if (model == null) return;
        try {
            model.release();
        } catch (RuntimeException | LinkageError failure) {
            Log.w("OfflineChatSpeech", "Model release failed", failure);
        }
    }

    private static OfflineTts openXiaoya(AssetManager assets) {
        OfflineTtsVitsModelConfig vits = new OfflineTtsVitsModelConfig();
        vits.setModel(ASSETS + "zh_CN-xiao_ya-medium.onnx");
        vits.setLexicon(ASSETS + "lexicon.txt");
        vits.setTokens(ASSETS + "tokens.txt");
        OfflineTtsModelConfig model = new OfflineTtsModelConfig();
        model.setVits(vits);
        model.setNumThreads(2);
        OfflineTtsConfig config = new OfflineTtsConfig();
        config.setModel(model);
        config.setRuleFsts(ASSETS + "phone.fst," + ASSETS + "date.fst," + ASSETS + "number.fst");
        return new OfflineTts(assets, config);
    }

    private static OfflineTts openKokoro(Context context) {
        if (!KokoroVoicePack.installed(context)) throw new IllegalStateException("Kokoro voice is missing");
        String dir = KokoroVoicePack.directory(context).getAbsolutePath() + File.separator;
        OfflineTtsKokoroModelConfig kokoro = new OfflineTtsKokoroModelConfig();
        kokoro.setModel(dir + "model.int8.onnx");
        kokoro.setVoices(dir + "voices.bin");
        kokoro.setTokens(dir + "tokens.txt");
        kokoro.setLexicon(dir + "lexicon-us-en.txt," + dir + "lexicon-zh.txt");
        OfflineTtsModelConfig model = new OfflineTtsModelConfig();
        model.setKokoro(kokoro);
        model.setNumThreads(Runtime.getRuntime().availableProcessors() >= 8 && canKeepKokoro(context) ? 3 : 2);
        OfflineTtsConfig config = new OfflineTtsConfig();
        config.setModel(model);
        config.setRuleFsts(dir + "phone-zh.fst," + dir + "date-zh.fst," + dir + "number-zh.fst");
        return new OfflineTts(null, config);
    }

    private static AudioTrack openTrack(int sampleRate) {
        int minBuffer = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT);
        if (minBuffer <= 0) throw new IllegalStateException("Invalid audio buffer size");
        return new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(Math.max(minBuffer, WRITE_FRAMES * Float.BYTES * 2))
            .build();
    }

    private void synthesize(Context context, boolean kokoro, boolean smooth) {
        OfflineTts model = null;
        boolean failed = false;
        try {
            if (cancelled || playbackFailed) return;
            if (kokoro) {
                if (cachedKokoro == null) cachedKokoro = openKokoro(context);
                model = cachedKokoro;
            } else {
                dropCachedKokoro();
                model = openXiaoya(context.getAssets());
            }
            sampleRate = model.sampleRate();
            if (sampleRate <= 0) throw new IllegalStateException("Invalid model sample rate");
            int speaker = kokoro ? KokoroVoicePack.SPEAKER : 0;
            boolean first = true;
            while (!cancelled && !playbackFailed) {
                String text = textSections.poll(100, TimeUnit.MILLISECONDS);
                if (text == null) {
                    if (inputDone && textSections.isEmpty()) break;
                    continue;
                }
                for (int start = 0; start < text.length() && !cancelled && !playbackFailed;) {
                    int limit = kokoro ? (first ? KOKORO_FIRST_SECTION_LENGTH : KOKORO_SECTION_LENGTH) : SECTION_LENGTH;
                    int end = smooth ? VoiceText.naturalSpeechEnd(text, start, KOKORO_NATURAL_SECTION_LENGTH)
                        : VoiceText.offlineSectionEnd(text, start, limit);
                    String section = text.substring(start, end).trim();
                    start = end;
                    if (section.isEmpty()) continue;
                    GeneratedAudio generated = model.generate(section, speaker, 1f);
                    if (generated == null || generated.getSamples().length == 0) continue;
                    float[] samples = generated.getSamples();
                    while (!cancelled && !playbackFailed) {
                        if (sections.offer(samples, 100, TimeUnit.MILLISECONDS)) break;
                    }
                    first = false;
                }
            }
        } catch (RuntimeException | LinkageError | InterruptedException failure) {
            Log.w("OfflineChatSpeech", "Offline synthesis failed", failure);
            synthesisError = (kokoro ? "晓晓" : "小雅") + "朗读失败，可以切换到系统音色";
            failed = true;
        } finally {
            synthesisDone = true;
            if (kokoro && model != null) {
                if (failed || !canKeepKokoro(context)) dropCachedKokoro();
                else scheduleKokoroRelease();
            } else {
                releaseModel(model);
            }
        }
    }

    private void play(boolean kokoro, boolean smooth, Handler main, Listener listener) {
        if (cancelled) return;
        AudioTrack track = null;
        String error;
        try {
            long written = 0;
            while (!cancelled) {
                float[] samples = sections.poll(100, TimeUnit.MILLISECONDS);
                if (samples == null) {
                    if (synthesisDone && sections.isEmpty()) break;
                    continue;
                }
                if (cancelled) return;
                if (track == null) {
                    List<float[]> initial = smooth ? bufferOpening(samples) : Collections.singletonList(samples);
                    if (cancelled) return;
                    track = openTrack(sampleRate);
                    track.play();
                    for (float[] buffered : initial)
                        written += write(track, buffered, written == 0, main, listener);
                } else {
                    written += write(track, samples, false, main, listener);
                }
            }
            if (cancelled) return;
            if (track != null) drain(track, written);
            error = synthesisError;
            if (error.isEmpty() && written == 0)
                error = (kokoro ? "晓晓" : "小雅") + "未能合成这段文字";
        } catch (RuntimeException | InterruptedException failure) {
            playbackFailed = true;
            Log.w("OfflineChatSpeech", "Offline playback failed", failure);
            error = "朗读播放失败，请检查媒体音频输出";
        } finally {
            if (track != null) {
                try { track.pause(); track.flush(); } catch (RuntimeException ignored) {}
                track.release();
            }
        }
        String result = error;
        main.post(() -> { if (!cancelled) listener.finished(result); });
    }

    private List<float[]> bufferOpening(float[] first) throws InterruptedException {
        List<float[]> initial = new ArrayList<>(SMOOTH_BUFFER_SECTIONS);
        initial.add(first);
        int frames = first.length;
        long deadline = SystemClock.elapsedRealtime() + SMOOTH_BUFFER_WAIT_MS;
        while (!cancelled && initial.size() < SMOOTH_BUFFER_SECTIONS && frames < sampleRate * SMOOTH_BUFFER_SECONDS) {
            long remaining = deadline - SystemClock.elapsedRealtime();
            if (remaining <= 0 || (synthesisDone && sections.isEmpty())) break;
            float[] next = sections.poll(Math.min(100, remaining), TimeUnit.MILLISECONDS);
            if (next != null) {
                initial.add(next);
                frames += next.length;
            }
        }
        return initial;
    }

    private int write(AudioTrack track, float[] samples, boolean first, Handler main, Listener listener) {
        int offset = 0;
        long deadline = SystemClock.elapsedRealtime() + 2500;
        while (offset < samples.length && !cancelled) {
            int count = track.write(samples, offset, Math.min(WRITE_FRAMES, samples.length - offset),
                AudioTrack.WRITE_NON_BLOCKING);
            if (count < 0) throw new IllegalStateException("Audio write failed: " + count);
            if (count == 0) {
                if (SystemClock.elapsedRealtime() >= deadline)
                    throw new IllegalStateException("Audio output stalled");
                SystemClock.sleep(10);
                continue;
            }
            SpeechMouthLevel.pushFloat(samples, offset, count);
            if (first && offset == 0) main.post(() -> { if (!cancelled) listener.started(); });
            deadline = SystemClock.elapsedRealtime() + 2500;
            offset += count;
        }
        return offset;
    }

    private void drain(AudioTrack track, long written) {
        long deadline = SystemClock.elapsedRealtime() + 2500;
        SpeechMouthLevel.clear();
        while (!cancelled && Integer.toUnsignedLong(track.getPlaybackHeadPosition()) < written) {
            if (SystemClock.elapsedRealtime() >= deadline)
                throw new IllegalStateException("Audio playback stalled");
            SystemClock.sleep(20);
        }
    }
}
