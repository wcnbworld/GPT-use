package com.requiem.pet;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import java.util.Calendar;
import java.util.Random;

/**
 * Non-destructive Live2D-style visual enhancements layered directly on top of
 * the user's existing sprite sheets and GIFs (zero body/head distortion or scissor cuts):
 * 1. Agile whole-screen iris/pupil eye tracking on open idle eyes.
 * 2. Contextual expression overlays matched by action ID, trigger, AND Chinese action name
 *    (blush & hearts on pat/click/wave, notes on reply/talk, sparkles on eat, Zzz late at night).
 */
final class PetLiveEffects {
    // Normalized eye centers & radii in 384x432 待机_修正版.png coordinate space
    private static final float L_EYE_X = 168.5f / 384f;
    private static final float R_EYE_X = 213.0f / 384f;
    private static final float EYE_Y = 115.3f / 432f;
    private static final float EYE_RX = 8.6f / 384f;
    private static final float EYE_RY = 7.8f / 432f;

    // Normalized cheek centers in 384x432 space
    private static final float L_CHEEK_X = 156f / 384f;
    private static final float R_CHEEK_X = 228f / 384f;
    private static final float CHEEK_Y = 130f / 432f;

    // Global screen-wide gaze target updated from PhoneControlService (Accessibility) or touch events
    private static volatile float globalTargetScreenX = -1f;
    private static volatile float globalTargetScreenY = -1f;
    private static volatile long globalTargetAtMs = 0L;

    static void setGlobalGazeScreenPoint(float screenX, float screenY, long nowMs) {
        globalTargetScreenX = screenX;
        globalTargetScreenY = screenY;
        globalTargetAtMs = nowMs;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final Random random = new Random();

    private float gazeX, gazeY;
    private float targetGazeX, targetGazeY;
    private long nextSaccadeAt;
    private long userGazeUntil;
    private long lastTickMs;

    PetLiveEffects() {
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
    }

    /** Quickly glance toward where the user touched on the pet window. */
    void onTouch(float localX, float localY, RectF bounds, long nowMs) {
        if (bounds == null || bounds.isEmpty()) return;
        float eyeMidX = bounds.left + bounds.width() * ((L_EYE_X + R_EYE_X) * 0.5f);
        float eyeMidY = bounds.top + bounds.height() * EYE_Y;
        float nx = clamp((localX - eyeMidX) / Math.max(1f, bounds.width() * 0.22f), -1f, 1f);
        float ny = clamp((localY - eyeMidY) / Math.max(1f, bounds.height() * 0.24f), -0.75f, 0.85f);
        targetGazeX = nx;
        targetGazeY = ny;
        userGazeUntil = nowMs + 2800L;
    }

    /**
     * Draws the intact base frame, optional agile whole-screen eye gaze shift,
     * and contextual expression overlays. Returns true if continuous frames are needed.
     */
    boolean drawFrameAndEffects(
            Canvas canvas,
            Bitmap frame,
            RectF bounds,
            String actionId,
            String actionTrigger,
            String actionName,
            long nowMs,
            int viewScreenX,
            int viewScreenY,
            float screenWidth,
            float screenHeight,
            boolean edge,
            boolean dragging,
            boolean reduceMotion,
            boolean eyeTrackingEnabled,
            boolean expressionOverlayEnabled) {
        if (frame == null || frame.isRecycled() || bounds == null || bounds.isEmpty()) return false;

        // Always draw the user's original sprite/GIF 100% intact (no head cut or body distortion)
        canvas.drawBitmap(frame, null, bounds, paint);
        if (reduceMotion || edge || dragging) return false;

        boolean needsNextFrame = false;
        String id = actionId == null ? "" : actionId;
        String trigger = actionTrigger == null ? "" : actionTrigger;
        String name = actionName == null ? "" : actionName;

        // 1. Agile whole-screen iris gaze tracking on open idle eyes (auto-skips blinking frames)
        if (eyeTrackingEnabled && ("idle".equals(id) || "idle".equals(trigger)) && hasOpenBlueEyes(frame)) {
            updateGaze(nowMs, bounds, viewScreenX, viewScreenY, screenWidth, screenHeight);
            if (Math.abs(gazeX) > 0.04f || Math.abs(gazeY) > 0.04f) {
                drawEyeShift(canvas, frame, bounds, L_EYE_X, EYE_Y, gazeX, gazeY);
                drawEyeShift(canvas, frame, bounds, R_EYE_X, EYE_Y, gazeX, gazeY);
            }
            needsNextFrame = true;
        }

        // 2. Contextual Live2D-style expression overlays (works for both built-in and custom_* actions)
        if (expressionOverlayEnabled) {
            if (isSpeaking(id, trigger, name)) {
                drawTalkingNotes(canvas, bounds, nowMs);
                needsNextFrame = true;
            } else if (isEating(id, name)) {
                drawEatingSparkles(canvas, bounds, nowMs);
                needsNextFrame = true;
            } else if (isAffection(id, trigger, name)) {
                drawBlush(canvas, bounds, 0.82f);
                drawFloatingHearts(canvas, bounds, nowMs);
                needsNextFrame = true;
            } else if (("idle".equals(id) || "idle".equals(trigger)) && isLateNight()) {
                drawSleepyZzz(canvas, bounds, nowMs);
                needsNextFrame = true;
            }
        }

        return needsNextFrame;
    }

    private void updateGaze(long nowMs, RectF bounds, int viewScreenX, int viewScreenY, float screenW, float screenH) {
        if (lastTickMs <= 0L) lastTickMs = nowMs;
        float dt = Math.min(0.05f, Math.max(0.008f, (nowMs - lastTickMs) / 1000f));
        lastTickMs = nowMs;

        // Priority 1: Whole-screen interaction target (from Accessibility clicks/scrolls/focus)
        long gAt = globalTargetAtMs;
        if (gAt > 0L && nowMs >= gAt && (nowMs - gAt) < 3500L && globalTargetScreenX >= 0f) {
            float eyeScreenX = viewScreenX + bounds.left + bounds.width() * ((L_EYE_X + R_EYE_X) * 0.5f);
            float eyeScreenY = viewScreenY + bounds.top + bounds.height() * EYE_Y;
            float normW = Math.max(160f, screenW * 0.25f);
            float normH = Math.max(200f, screenH * 0.28f);
            targetGazeX = clamp((globalTargetScreenX - eyeScreenX) / normW, -1f, 1f);
            targetGazeY = clamp((globalTargetScreenY - eyeScreenY) / normH, -0.75f, 0.85f);
        } else if (nowMs >= userGazeUntil && nowMs >= nextSaccadeAt) {
            // Priority 2: Lively natural idle eye glances
            float roll = random.nextFloat();
            if (roll < 0.35f) {
                targetGazeX = 0f;
                targetGazeY = 0f;
            } else if (roll < 0.75f) {
                targetGazeX = (random.nextBoolean() ? 1f : -1f) * (0.55f + random.nextFloat() * 0.45f);
                targetGazeY = (random.nextFloat() - 0.5f) * 0.45f;
            } else {
                targetGazeX = (random.nextFloat() - 0.5f) * 0.65f;
                targetGazeY = -0.45f + random.nextFloat() * 0.70f;
            }
            nextSaccadeAt = nowMs + 1600L + random.nextInt(2200);
        }

        // Agile eye saccade response
        float speed = Math.min(1f, dt * 14.5f);
        gazeX += (targetGazeX - gazeX) * speed;
        gazeY += (targetGazeY - gazeY) * speed;
    }

    /** Checks whether the current frame has open blue irises (auto-skips blinking frames). */
    private static boolean hasOpenBlueEyes(Bitmap frame) {
        int w = frame.getWidth(), h = frame.getHeight();
        if (w < 64 || h < 64) return false;
        return isBlueIrisPixel(frame, Math.round(w * L_EYE_X), Math.round(h * EYE_Y))
                && isBlueIrisPixel(frame, Math.round(w * R_EYE_X), Math.round(h * EYE_Y));
    }

    private static boolean isBlueIrisPixel(Bitmap bmp, int cx, int cy) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int blueHits = 0;
        for (int dy = -2; dy <= 2; dy += 2) {
            for (int dx = -2; dx <= 2; dx += 2) {
                int x = Math.max(0, Math.min(w - 1, cx + dx));
                int y = Math.max(0, Math.min(h - 1, cy + dy));
                int c = bmp.getPixel(x, y);
                if (Color.alpha(c) < 180) continue;
                int r = Color.red(c), b = Color.blue(c);
                if (b > r + 24 && b > 95) blueHits++;
            }
        }
        return blueHits >= 2;
    }

    private void drawEyeShift(Canvas canvas, Bitmap frame, RectF bounds, float normCx, float normCy, float gx, float gy) {
        float cx = bounds.left + bounds.width() * normCx;
        float cy = bounds.top + bounds.height() * normCy;
        float rx = bounds.width() * EYE_RX;
        float ry = bounds.height() * EYE_RY;
        float dx = gx * rx * 0.56f;
        float dy = gy * ry * 0.40f;

        int save = canvas.save();
        try {
            clipPath.reset();
            clipPath.addOval(cx - rx, cy - ry, cx + rx, cy + ry, Path.Direction.CW);
            canvas.clipPath(clipPath);

            // Clean sclera base inside clipped eye opening
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFF8F4F6);
            canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paint);

            int fw = frame.getWidth(), fh = frame.getHeight();
            int sx0 = Math.max(0, Math.round((normCx - EYE_RX) * fw));
            int sy0 = Math.max(0, Math.round((normCy - EYE_RY) * fh));
            int sx1 = Math.min(fw, Math.round((normCx + EYE_RX) * fw));
            int sy1 = Math.min(fh, Math.round((normCy + EYE_RY) * fh));
            srcRect.set(sx0, sy0, sx1, sy1);
            dstRect.set(cx - rx + dx, cy - ry + dy, cx + rx + dx, cy + ry + dy);
            paint.setAlpha(255);
            canvas.drawBitmap(frame, srcRect, dstRect, paint);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private void drawBlush(Canvas canvas, RectF bounds, float strength) {
        float radius = bounds.width() * 0.062f;
        if (radius < 2f) return;
        int alpha = Math.round(135 * clamp(strength, 0f, 1f));
        drawCheekGlow(canvas, bounds.left + bounds.width() * L_CHEEK_X, bounds.top + bounds.height() * CHEEK_Y, radius, alpha);
        drawCheekGlow(canvas, bounds.left + bounds.width() * R_CHEEK_X, bounds.top + bounds.height() * CHEEK_Y, radius, alpha);
    }

    private void drawCheekGlow(Canvas canvas, float cx, float cy, float r, int alpha) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, r, Color.argb(alpha, 255, 110, 140), Color.argb(0, 255, 110, 140), Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
    }

    private void drawFloatingHearts(Canvas canvas, RectF bounds, long nowMs) {
        float size = bounds.width() * 0.095f;
        textPaint.setTextSize(size);
        for (int i = 0; i < 3; i++) {
            float phase = ((nowMs + i * 500L) % 1500L) / 1500f;
            float alpha = (float) Math.sin(phase * Math.PI);
            float baseX = bounds.left + bounds.width() * (i == 0 ? 0.22f : (i == 1 ? 0.79f : 0.66f));
            float sway = (float) Math.sin(phase * Math.PI * 2.0 + i) * bounds.width() * 0.028f;
            float y = bounds.top + bounds.height() * (0.21f - phase * 0.15f);
            textPaint.setColor(Color.argb(Math.round(alpha * 235), 246, 98, 136));
            canvas.drawText("♥", baseX + sway, y, textPaint);
        }
    }

    private void drawTalkingNotes(Canvas canvas, RectF bounds, long nowMs) {
        float size = bounds.width() * 0.09f;
        textPaint.setTextSize(size);
        for (int i = 0; i < 2; i++) {
            float phase = ((nowMs + i * 700L) % 1400L) / 1400f;
            float alpha = (float) Math.sin(phase * Math.PI);
            float x = bounds.left + bounds.width() * (0.76f + i * 0.10f) + (float) Math.sin(phase * 6.28f) * bounds.width() * 0.025f;
            float y = bounds.top + bounds.height() * (0.20f - phase * 0.13f);
            textPaint.setColor(Color.argb(Math.round(alpha * 230), 66, 152, 98));
            canvas.drawText(i == 0 ? "♪" : "♫", x, y, textPaint);
        }
    }

    private void drawEatingSparkles(Canvas canvas, RectF bounds, long nowMs) {
        float size = bounds.width() * 0.085f;
        textPaint.setTextSize(size);
        for (int i = 0; i < 3; i++) {
            float phase = ((nowMs + i * 530L) % 1600L) / 1600f;
            float alpha = (float) Math.sin(phase * Math.PI);
            float x = bounds.left + bounds.width() * (i == 0 ? 0.20f : (i == 1 ? 0.80f : 0.50f));
            float y = bounds.top + bounds.height() * (0.24f - phase * 0.12f);
            textPaint.setColor(Color.argb(Math.round(alpha * 230), 245, 178, 56));
            canvas.drawText("✦", x, y, textPaint);
        }
    }

    private void drawSleepyZzz(Canvas canvas, RectF bounds, long nowMs) {
        String[] letters = {"z", "Z", "Z"};
        for (int i = 0; i < 3; i++) {
            float phase = ((nowMs + i * 900L) % 2700L) / 2700f;
            float alpha = (float) Math.sin(phase * Math.PI);
            textPaint.setTextSize(bounds.width() * (0.06f + i * 0.016f));
            float x = bounds.left + bounds.width() * (0.74f + phase * 0.08f);
            float y = bounds.top + bounds.height() * (0.22f - phase * 0.15f);
            textPaint.setColor(Color.argb(Math.round(alpha * 195), 118, 146, 186));
            canvas.drawText(letters[i], x, y, textPaint);
        }
    }

    static boolean isSpeaking(String id, String trigger, String name) {
        return ActionRules.REPLY.equals(trigger) || "reply".equals(id) || "talk".equals(id) || "speak".equals(id)
                || name.contains("说") || name.contains("聊") || name.contains("讲") || name.contains("唱");
    }

    private static boolean isEating(String id, String name) {
        return "feed".equals(id) || "eat".equals(id) || name.contains("吃") || name.contains("饭") || name.contains("喂");
    }

    private static boolean isAffection(String id, String trigger, String name) {
        if ("touch".equals(id) || "happy".equals(id) || "pat".equals(id)) return true;
        if (trigger.startsWith("click") || "hold".equals(trigger)) return true;
        return name.contains("摸") || name.contains("挥手") || name.contains("开心") || name.contains("笑") || name.contains("爱") || name.contains("互动");
    }

    private static boolean isLateNight() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return hour >= 23 || hour < 6;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
