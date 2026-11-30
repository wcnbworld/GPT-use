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
 * the user's existing sprite sheets and GIFs (no body stretching, breathing, or spring bounce):
 * 1. Subtle eye gaze tracking on open idle eyes (auto-pauses on blinks/non-idle actions).
 * 2. Contextual expression overlays (blush & floating hearts on pat/happy, notes on talk, Zzz late at night).
 */
final class PetLiveEffects {
    // Normalized eye centers & radii in 384x432 待机_修正版.png coordinate space
    private static final float L_EYE_X = 168.5f / 384f;
    private static final float R_EYE_X = 213.0f / 384f;
    private static final float EYE_Y = 115.3f / 432f;
    private static final float EYE_RX = 8.2f / 384f;
    private static final float EYE_RY = 7.6f / 432f;

    // Normalized cheek centers in 384x432 space
    private static final float L_CHEEK_X = 156f / 384f;
    private static final float R_CHEEK_X = 228f / 384f;
    private static final float CHEEK_Y = 130f / 432f;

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

    /** Gently glance toward where the user touched on the pet window. */
    void onTouch(float localX, float localY, RectF bounds, long nowMs) {
        if (bounds == null || bounds.isEmpty()) return;
        float eyeMidX = bounds.left + bounds.width() * ((L_EYE_X + R_EYE_X) * 0.5f);
        float eyeMidY = bounds.top + bounds.height() * EYE_Y;
        float nx = clamp((localX - eyeMidX) / Math.max(1f, bounds.width() * 0.35f), -1f, 1f);
        float ny = clamp((localY - eyeMidY) / Math.max(1f, bounds.height() * 0.35f), -0.65f, 0.75f);
        targetGazeX = nx;
        targetGazeY = ny;
        userGazeUntil = nowMs + 2600L;
    }

    /** Returns true if continuous animation frames are needed for smooth eye/particle motion. */
    boolean draw(Canvas canvas, Bitmap frame, RectF bounds, String action, long nowMs, boolean edge, boolean dragging, boolean reduceMotion) {
        if (reduceMotion || edge || dragging || frame == null || frame.isRecycled() || bounds == null || bounds.isEmpty()) {
            return false;
        }
        boolean needsNextFrame = false;

        // 1. Eye tracking on idle frames when open blue irises are detected
        if ("idle".equals(action) && hasOpenBlueEyes(frame)) {
            updateGaze(nowMs);
            if (Math.abs(gazeX) > 0.05f || Math.abs(gazeY) > 0.05f) {
                drawEyeShift(canvas, frame, bounds, L_EYE_X, EYE_Y, gazeX, gazeY);
                drawEyeShift(canvas, frame, bounds, R_EYE_X, EYE_Y, gazeX, gazeY);
            }
            needsNextFrame = true;
        }

        // 2. Contextual Live2D-style expression overlays
        String act = action == null ? "" : action;
        if (isAffectionAction(act)) {
            drawBlush(canvas, bounds, 0.72f);
            drawFloatingHearts(canvas, bounds, nowMs);
            needsNextFrame = true;
        } else if (isSpeakingAction(act)) {
            drawTalkingNotes(canvas, bounds, nowMs);
            needsNextFrame = true;
        } else if ("idle".equals(act) && isLateNight()) {
            drawSleepyZzz(canvas, bounds, nowMs);
            needsNextFrame = true;
        }

        return needsNextFrame;
    }

    private void updateGaze(long nowMs) {
        if (lastTickMs <= 0L) lastTickMs = nowMs;
        float dt = Math.min(0.05f, Math.max(0.008f, (nowMs - lastTickMs) / 1000f));
        lastTickMs = nowMs;

        if (nowMs >= userGazeUntil && nowMs >= nextSaccadeAt) {
            // Natural subtle idle glance pattern (mostly center, occasional gentle side glance)
            float roll = random.nextFloat();
            if (roll < 0.45f) {
                targetGazeX = 0f;
                targetGazeY = 0f;
            } else if (roll < 0.72f) {
                targetGazeX = (random.nextBoolean() ? 1f : -1f) * (0.45f + random.nextFloat() * 0.45f);
                targetGazeY = (random.nextFloat() - 0.5f) * 0.35f;
            } else {
                targetGazeX = (random.nextFloat() - 0.5f) * 0.5f;
                targetGazeY = -0.35f + random.nextFloat() * 0.55f;
            }
            nextSaccadeAt = nowMs + 2200L + random.nextInt(2800);
        }

        float speed = Math.min(1f, dt * 7.5f);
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
                if (b > r + 28 && b > 105) blueHits++;
            }
        }
        return blueHits >= 2;
    }

    /** Shifts the iris cleanly within the eye opening without touching eyelashes or hair. */
    private void drawEyeShift(Canvas canvas, Bitmap frame, RectF bounds, float normCx, float normCy, float gx, float gy) {
        float cx = bounds.left + bounds.width() * normCx;
        float cy = bounds.top + bounds.height() * normCy;
        float rx = bounds.width() * EYE_RX;
        float ry = bounds.height() * EYE_RY;
        float dx = gx * rx * 0.34f;
        float dy = gy * ry * 0.24f;

        int save = canvas.save();
        try {
            clipPath.reset();
            clipPath.addOval(cx - rx, cy - ry, cx + rx, cy + ry, Path.Direction.CW);
            canvas.clipPath(clipPath);

            // Soft sclera base inside the clipped eye opening so shifting iris never leaves dark ghost edges
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFF6F2F4);
            canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paint);

            // Draw the original iris region shifted slightly toward the gaze direction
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
        float radius = bounds.width() * 0.055f;
        if (radius < 2f) return;
        int alpha = Math.round(115 * clamp(strength, 0f, 1f));
        drawCheekGlow(canvas, bounds.left + bounds.width() * L_CHEEK_X, bounds.top + bounds.height() * CHEEK_Y, radius, alpha);
        drawCheekGlow(canvas, bounds.left + bounds.width() * R_CHEEK_X, bounds.top + bounds.height() * CHEEK_Y, radius, alpha);
    }

    private void drawCheekGlow(Canvas canvas, float cx, float cy, float r, int alpha) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, r, Color.argb(alpha, 255, 118, 146), Color.argb(0, 255, 118, 146), Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
    }

    private void drawFloatingHearts(Canvas canvas, RectF bounds, long nowMs) {
        float size = bounds.width() * 0.085f;
        textPaint.setTextSize(size);
        for (int i = 0; i < 3; i++) {
            float phase = ((nowMs + i * 520L) % 1600L) / 1600f;
            float alpha = (float) Math.sin(phase * Math.PI);
            float baseX = bounds.left + bounds.width() * (i == 0 ? 0.24f : (i == 1 ? 0.78f : 0.66f));
            float sway = (float) Math.sin(phase * Math.PI * 2.0 + i) * bounds.width() * 0.025f;
            float y = bounds.top + bounds.height() * (0.20f - phase * 0.14f);
            textPaint.setColor(Color.argb(Math.round(alpha * 220), 244, 108, 142));
            canvas.drawText("♥", baseX + sway, y, textPaint);
        }
    }

    private void drawTalkingNotes(Canvas canvas, RectF bounds, long nowMs) {
        float size = bounds.width() * 0.08f;
        textPaint.setTextSize(size);
        for (int i = 0; i < 2; i++) {
            float phase = ((nowMs + i * 750L) % 1500L) / 1500f;
            float alpha = (float) Math.sin(phase * Math.PI);
            float x = bounds.left + bounds.width() * (0.76f + i * 0.09f) + (float) Math.sin(phase * 6.28f) * bounds.width() * 0.02f;
            float y = bounds.top + bounds.height() * (0.19f - phase * 0.12f);
            textPaint.setColor(Color.argb(Math.round(alpha * 215), 78, 158, 108));
            canvas.drawText(i == 0 ? "♪" : "♫", x, y, textPaint);
        }
    }

    private void drawSleepyZzz(Canvas canvas, RectF bounds, long nowMs) {
        String[] letters = {"z", "Z", "Z"};
        for (int i = 0; i < 3; i++) {
            float phase = ((nowMs + i * 900L) % 2700L) / 2700f;
            float alpha = (float) Math.sin(phase * Math.PI);
            textPaint.setTextSize(bounds.width() * (0.055f + i * 0.015f));
            float x = bounds.left + bounds.width() * (0.74f + phase * 0.08f);
            float y = bounds.top + bounds.height() * (0.22f - phase * 0.15f);
            textPaint.setColor(Color.argb(Math.round(alpha * 185), 118, 146, 186));
            canvas.drawText(letters[i], x, y, textPaint);
        }
    }

    private static boolean isAffectionAction(String action) {
        return "touch".equals(action) || "happy".equals(action) || "pat".equals(action)
                || action.contains("pat") || action.contains("touch") || action.contains("happy");
    }

    private static boolean isSpeakingAction(String action) {
        return "reply".equals(action) || "talk".equals(action) || "speak".equals(action);
    }

    private static boolean isLateNight() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return hour >= 23 || hour < 6;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
