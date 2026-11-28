package com.requiem.pet;

import android.Manifest;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.io.File;
import java.io.IOException;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Short-lived, local playback. Busy or uncertain routes drop the announcement. */
final class HeadphoneAnnouncements {
    private static final AudioAttributes MEDIA = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private final Context context;
    private final AudioManager audio;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final BooleanSupplier allowed;
    // Both the foreground test and the overlay use the main looper.
    private static Job active;
    private static volatile String status = "";
    static String status() { return status; }

    HeadphoneAnnouncements(Context context, BooleanSupplier allowed) {
        this.context = context;
        this.allowed = allowed;
        audio = context.getSystemService(AudioManager.class);
    }

    static boolean supported() { return Build.VERSION.SDK_INT >= 33; }
    private static android.content.SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("headphone_announcements", Context.MODE_PRIVATE);
    }
    static boolean enabled(Context context) { return preferences(context).getBoolean("enabled", false); }
    static boolean headphonesOnly(Context context) { return preferences(context).getBoolean("headphonesOnly", true); }
    static boolean playOverMedia(Context context) { return preferences(context).getBoolean("playOverMedia", false); }

    static boolean configure(Context context, String option, boolean value) {
        switch (option) {
            case "enabled": case "headphonesOnly": case "playOverMedia":
                if (!preferences(context).edit().putBoolean(option, value).commit()) return false;
                if (active != null) active.finish("播报设置已更改");
                status = "";
                return true;
            default: return false;
        }
    }

    private boolean mediaBlocksPlayback() {
        return !playOverMedia(context) && audio.isMusicActive();
    }

    private AudioDeviceInfo unavailable(boolean diagnose, String reason) {
        if (diagnose) status = reason;
        return null;
    }

    private AudioDeviceInfo route(boolean diagnose) {
        if (!supported() || audio == null) return unavailable(diagnose, "系统无法检查媒体输出");
        if (!enabled(context)) return unavailable(diagnose, "请先开启语音播报");
        boolean headphonesOnly = headphonesOnly(context);
        if (headphonesOnly && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
            return unavailable(diagnose, "未授予附近设备权限");
        if (!allowed.getAsBoolean()) return unavailable(diagnose, "当前处于免打扰、锁屏或语音输入状态");
        if (audio.getMode() != AudioManager.MODE_NORMAL) return unavailable(diagnose, "通话或语音模式占用音频");
        try {
            var devices = audio.getAudioDevicesForAttributes(MEDIA);
            if (devices.size() != 1) return unavailable(diagnose, "系统未返回唯一的媒体输出设备");
            AudioDeviceInfo device = devices.get(0);
            if (!headphonesOnly) return device;
            if (device.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET) return device;
            if (device.getType() != AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
                return unavailable(diagnose, "当前媒体输出不是蓝牙耳机，请检查手机的媒体输出选择");
            if (device.getAddress().isEmpty()) return unavailable(diagnose, "系统未提供蓝牙设备标识");
            BluetoothManager bluetooth = context.getSystemService(BluetoothManager.class);
            if (bluetooth == null || bluetooth.getAdapter() == null) return unavailable(diagnose, "蓝牙服务暂不可用");
            BluetoothClass kind = bluetooth.getAdapter().getRemoteDevice(device.getAddress()).getBluetoothClass();
            if (kind == null) return unavailable(diagnose, "系统未提供蓝牙设备类别");
            int type = kind.getDeviceClass();
            return type == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES
                || type == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET ? device
                    : unavailable(diagnose, "已检测到蓝牙媒体输出，但系统未将设备标记为耳机");
        } catch (RuntimeException unavailable) { return unavailable(diagnose, "系统未能读取媒体输出"); }
    }

    Runnable offer(String text) {
        if (active != null || text == null || text.isBlank() || NotificationPolicy.sensitive("", text)) return null;
        AudioDeviceInfo device = route(true);
        if (device == null) return null;
        if (mediaBlocksPlayback()) { status = "媒体正在播放，本次已跳过"; return null; }
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) { status = "媒体音量为零"; return null; }
        status = "正在准备中文语音…";
        Job job = new Job(device, NotificationPolicy.cap(text, 240));
        active = job;
        try {
            job.file = File.createTempFile("headphone-notice-", ".wav", context.getCacheDir());
            job.tts = new TextToSpeech(context.getApplicationContext(), result -> main.post(() -> job.synthesize(result)));
            main.postDelayed(job.timeout, 12000);
        } catch (IOException | RuntimeException failure) { job.finish("无法启动系统语音引擎"); }
        return () -> job.finish("已关闭气泡，播报已停止");
    }

    void stop() { if (active != null && active.owner == this) active.finish("播报已停止"); }

    private final class Job {
        final AudioDeviceInfo destination;
        final String text;
        final HeadphoneAnnouncements owner = HeadphoneAnnouncements.this;
        boolean audible, rewinding;
        final Runnable timeout = () -> finish(audible ? "播报超时已停止" : "语音准备或媒体输出确认超时");
        final Runnable monitor = this::verifyRoute;
        TextToSpeech tts;
        MediaPlayer player;
        AudioFocusRequest focus;
        File file;

        Job(AudioDeviceInfo destination, String text) { this.destination = destination; this.text = text; }

        boolean sameRoute() {
            AudioDeviceInfo current = route(false);
            return current != null && current.getId() == destination.getId();
        }

        void synthesize(int status) {
            if (active != this) return;
            try {
                if (status != TextToSpeech.SUCCESS) { finish("系统语音引擎初始化失败"); return; }
                if (!canStart()) return;
                Set<Voice> voices = tts.getVoices();
                Voice voice = voices == null ? null : voices.stream().filter(v -> v.getLocale() != null
                    && "zh".equals(v.getLocale().getLanguage()) && !v.isNetworkConnectionRequired()
                    && (v.getFeatures() == null || !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))
                    .max(java.util.Comparator.comparingInt(Voice::getQuality)).orElse(null);
                if (voice == null || tts.setVoice(voice) != TextToSpeech.SUCCESS) { finish("没有可用的离线中文语音，请在系统文字转语音设置中安装"); return; }
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) {}
                    @Override public void onDone(String id) { main.post(Job.this::preparePlayback); }
                    @Override public void onError(String id) { main.post(() -> finish("系统语音合成失败")); }
                });
                if (tts.synthesizeToFile(text, new android.os.Bundle(), file, "announcement") != TextToSpeech.SUCCESS) finish("语音引擎未接受合成请求");
            } catch (RuntimeException failure) { finish("系统语音或播放接口出错"); }
        }

        boolean canStart() {
            AudioDeviceInfo current = route(true);
            if (current == null) { finish(status); return false; }
            if (current.getId() != destination.getId()) { finish("媒体输出已切换"); return false; }
            if (mediaBlocksPlayback()) { finish("媒体正在播放，本次已跳过"); return false; }
            return true;
        }

        void preparePlayback() {
            if (active != this) return;
            if (!canStart()) return;
            try {
                player = new MediaPlayer();
                player.setAudioAttributes(MEDIA);
                // Follow the system's media route. Some players reject a preferred device
                // even when Android already routes media to that device.
                player.setVolume(0f, 0f);
                player.setDataSource(file.getAbsolutePath());
                player.setOnCompletionListener(mp -> finish(audible ? "已完成语音播报" : "未确认实际媒体输出，未播放声音"));
                player.setOnErrorListener((mp, what, extra) -> { finish("系统播放器无法播放合成语音"); return true; });
                player.setOnPreparedListener(mp -> startPlayback());
                if(android.os.Build.VERSION.SDK_INT>=28)player.addOnRoutingChangedListener(router -> { if (active == this && audible) verifyRoute(); }, main);
                player.prepareAsync();
            } catch (IOException | RuntimeException failure) { finish("无法读取或准备合成语音"); }
        }

        void startPlayback() {
            if (active != this) return;
            try {
                if (!canStart()) return;
                if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) { finish("媒体音量为零"); return; }
                focus = new AudioFocusRequest.Builder(playOverMedia(context)
                    ? AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK : AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(MEDIA).setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(change -> { if (change < 0) finish("音频被其他应用接管，已停止"); }, main).build();
                if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { finish("系统未授予音频焦点"); return; }
                if (!canStart()) return;
                status = "正在确认媒体输出…";
                WakeWordService.speechState(this, true);
                player.start();
                verifyRoute();
            } catch (RuntimeException failure) { finish("系统语音或播放接口出错"); }
        }

        void verifyRoute() {
            if (active != this) return;
            try {
                AudioDeviceInfo actual = android.os.Build.VERSION.SDK_INT>=28?player.getRoutedDevice():destination;
                if (!sameRoute() || (actual != null && actual.getId() != destination.getId())
                    || (actual == null && audible)) { finish("媒体输出已断开、切换或无法确认"); return; }
                if (actual != null && !audible && !rewinding) {
                    // Rewind the muted probe before enabling sound.
                    rewinding = true;
                    player.setOnSeekCompleteListener(mp -> unmute());
                    player.seekTo(0, MediaPlayer.SEEK_CLOSEST);
                }
                main.removeCallbacks(monitor);
                main.postDelayed(monitor, 100);
            } catch (RuntimeException failure) { finish("系统语音或播放接口出错"); }
        }

        void unmute() {
            if (active != this) return;
            try {
                AudioDeviceInfo actual = android.os.Build.VERSION.SDK_INT>=28?player.getRoutedDevice():destination;
                if (!sameRoute() || actual == null || actual.getId() != destination.getId()) { finish("媒体输出已断开、切换或无法确认"); return; }
                player.setVolume(1f, 1f);
                audible = true;
                status = "正在语音播报";
                main.removeCallbacks(timeout);
                main.postDelayed(timeout, 45000);
            } catch (RuntimeException failure) { finish("系统语音或播放接口出错"); }
        }

        void finish(String reason) {
            if (active != this) return;
            active = null;
            status = reason;
            main.removeCallbacks(timeout);
            main.removeCallbacks(monitor);
            if (player != null) try { player.release(); } catch (RuntimeException ignored) {}
            if (focus != null) try { audio.abandonAudioFocusRequest(focus); } catch (RuntimeException ignored) {}
            if (tts != null) try { tts.shutdown(); } catch (RuntimeException ignored) {}
            WakeWordService.speechState(this, false);
            if (file != null) file.delete();
        }
    }
}
