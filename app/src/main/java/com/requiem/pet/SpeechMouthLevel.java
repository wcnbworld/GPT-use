package com.requiem.pet;

import android.os.SystemClock;

/**
 * Real-time TTS PCM audio amplitude tracker for audio-driven lip-sync
 * on the user's existing talking sprite sheets (e.g. 12-frame 说话精灵图).
 */
final class SpeechMouthLevel {
    private static volatile float smoothedLevel;
    private static volatile long updatedAtMs;

    private SpeechMouthLevel() {}

    static void pushFloat(float[] samples, int offset, int count) {
        if (samples == null || count <= 0) return;
        int end = Math.min(samples.length, offset + count);
        double sumSq = 0.0;
        int n = 0;
        for (int i = Math.max(0, offset); i < end; i += 2) {
            float s = samples[i];
            sumSq += s * s;
            n++;
        }
        if (n > 0) update((float) Math.sqrt(sumSq / n));
    }

    static void pushPcm16(short[] samples, int offset, int count) {
        if (samples == null || count <= 0) return;
        int end = Math.min(samples.length, offset + count);
        double sumSq = 0.0;
        int n = 0;
        for (int i = Math.max(0, offset); i < end; i += 2) {
            float s = samples[i] / 32768f;
            sumSq += s * s;
            n++;
        }
        if (n > 0) update((float) Math.sqrt(sumSq / n));
    }

    private static void update(float rms) {
        // Map typical speech RMS (0.02..0.22) cleanly into 0..1 with fast attack & smooth release
        float target = Math.min(1f, Math.max(0f, (rms - 0.012f) * 5.6f));
        float prev = smoothedLevel;
        float alpha = target > prev ? 0.65f : 0.35f;
        smoothedLevel = prev + (target - prev) * alpha;
        updatedAtMs = SystemClock.uptimeMillis();
    }

    static void clear() {
        smoothedLevel = 0f;
        updatedAtMs = 0L;
    }

    static boolean isFresh(long nowMs) {
        long at = updatedAtMs;
        return at > 0L && nowMs >= at && (nowMs - at) < 380L;
    }

    static float level(long nowMs) {
        return isFresh(nowMs) ? smoothedLevel : 0f;
    }

    /**
     * Select the best lip-sync frame index for the user's talk sprite sheet.
     * Supports the 12-frame 说话精灵图_抗锯齿_v4.png layout (closed: 0/5/11, small: 1/6/10,
     * medium: 2/4/7/9, wide: 3) as well as generic multi-frame talk sheets.
     */
    static int selectFrame(int frameCount, long nowMs) {
        if (frameCount <= 1) return 0;
        float v = level(nowMs);
        int beat = (int) ((nowMs / 130L) & 0xFF);
        if (frameCount == 12) {
            if (v < 0.09f) return 0;
            if (v < 0.32f) {
                int[] small = {1, 6, 10};
                return small[beat % small.length];
            }
            if (v < 0.66f) {
                int[] medium = {2, 4, 7, 9};
                return medium[beat % medium.length];
            }
            return (beat & 1) == 0 ? 3 : 7;
        }
        if (v < 0.09f) return 0;
        int idx = 1 + Math.round(v * (frameCount - 2));
        return Math.max(0, Math.min(frameCount - 1, idx));
    }
}
