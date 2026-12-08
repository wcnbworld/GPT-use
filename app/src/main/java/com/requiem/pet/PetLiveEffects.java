package com.requiem.pet;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import java.io.IOException;
import java.io.InputStream;
import java.util.Calendar;
import java.util.Random;
import java.lang.ref.WeakReference;

/**
 * Non-destructive Live2D-style visual enhancements layered directly on top of
 * the user's existing sprite sheets and GIFs:
 * 1. Harmonious eye gaze + neck/torso follow-through strictly isolated to pure idle open-eye frames
 *    (matching user-tuned parameters: eye range 124%, head follow 89%, agility 20).
 * 2. Contextual expression overlays matched by action ID, trigger, and Chinese action name.
 */
final class PetLiveEffects {
    private static final String ASSET_DIR = "live-pet/";

    // Tuned parameters from user demo verification
    private static final float EYE_RANGE_SCALE = 1.24f;
    private static final float HEAD_FOLLOW_SCALE = 0.89f;
    private static final float GAZE_SPEED = 20.0f;

    // Normalized eye geometry in 384x432 待机_修正版.png coordinate space
    private static final float L_SCLERA_X = 167.5f / 384f;
    private static final float R_SCLERA_X = 214.0f / 384f;
    private static final float EYE_Y = 115.0f / 432f;
    private static final float SCLERA_RX = 11.8f / 384f;
    private static final float SCLERA_RY = 9.4f / 432f;

    private static final float L_IRIS_X = 168.5f / 384f;
    private static final float R_IRIS_X = 213.0f / 384f;
    private static final float IRIS_RX = 8.0f / 384f;
    private static final float IRIS_RY = 8.0f / 432f;

    private static final float MAX_OUTER_X = 4.0f / 384f;
    private static final float MAX_INNER_X = 2.1f / 384f;
    private static final float MAX_UP_Y = 1.4f / 432f;
    private static final float MAX_DOWN_Y = 1.6f / 432f;

    // Neck & foot pivots in 384x432 space
    private static final float NECK_X = 192.0f / 384f;
    private static final float NECK_Y = 152.0f / 432f;
    private static final float FOOT_X = 0.50f;
    private static final float FOOT_Y = 0.94f;

    // Normalized cheek centers
    private static final float L_CHEEK_X = 156f / 384f;
    private static final float R_CHEEK_X = 228f / 384f;
    private static final float CHEEK_Y = 130f / 432f;

    private static volatile float globalTargetScreenX = -1f;
    private static volatile float globalTargetScreenY = -1f;
    private static volatile long globalTargetAtMs = 0L;

    private static volatile boolean activePointerDown;
    private static volatile float activePointerScreenX = -1f;
    private static volatile float activePointerScreenY = -1f;

    static void setGlobalGazeScreenPoint(float screenX, float screenY, long nowMs) {
        globalTargetScreenX = screenX;
        globalTargetScreenY = screenY;
        globalTargetAtMs = nowMs;
        PetService.invalidatePet();
    }

    static void setActivePointerScreenPoint(float screenX, float screenY) {
        activePointerScreenX = screenX;
        activePointerScreenY = screenY;
        activePointerDown = true;
        PetService.invalidatePet();
    }

    static void clearActivePointer() {
        activePointerDown = false;
        PetService.invalidatePet();
    }

    static boolean readGlobalGaze(long nowMs, float[] outXY) {
        if (activePointerDown && activePointerScreenX >= 0f && activePointerScreenY >= 0f) {
            outXY[0] = activePointerScreenX;
            outXY[1] = activePointerScreenY;
            return true;
        }
        if (globalTargetScreenX >= 0f && globalTargetScreenY >= 0f && nowMs - globalTargetAtMs <= 4500L) {
            outXY[0] = globalTargetScreenX;
            outXY[1] = globalTargetScreenY;
            return true;
        }
        return false;
    }

    private final Context appContext;
    private final NaturalBlink blink;
    void resetBlink(){blink.reset();}
    long blinkDelay(long now){return blink.delay(now);}
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint scleraPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final Random random = new Random();

    private Bitmap headLayer;
    private Bitmap bodyLayer;
    private Bitmap layerReference;
    // Bitmap identity alone is insufficient: mutable frames can change in place.
    private final LiveFrameIdentityCache<Bitmap> layerMatches = new LiveFrameIdentityCache<>();
    private WeakReference<Bitmap> irisSource = new WeakReference<>(null);
    private int irisSourceGeneration;

    private Bitmap leftIris;
    private Bitmap rightIris;
    private boolean layersAttempted;
    private boolean layersReady;

    private boolean localOnly;
    void localTracking(boolean enabled){localOnly=enabled;}
    private float gazeX, gazeY;
    private float headX, headY;
    private float targetGazeX, targetGazeY;
    private long nextSaccadeAt;
    private long userGazeUntil;
    private long lastTickMs;

    PetLiveEffects(Context context) {
        this.appContext = context.getApplicationContext();
        blink=new NaturalBlink(context);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
    }

    void onTouch(float localX, float localY, RectF bounds, long nowMs) {
        if (bounds == null || bounds.isEmpty()) return;
        float eyeMidX = bounds.left + bounds.width() * 0.50f;
        float eyeMidY = bounds.top + bounds.height() * EYE_Y;
        targetGazeX = clamp((localX - eyeMidX) / Math.max(1f, bounds.width() * 0.25f), -1f, 1f);
        targetGazeY = clamp((localY - eyeMidY) / Math.max(1f, bounds.height() * 0.25f), -0.85f, 0.85f);
        userGazeUntil = nowMs + 1200L;
    }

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
            boolean expressionOverlayEnabled,
            boolean naturalBlinkEnabled) {
        if (frame == null || frame.isRecycled() || bounds == null || bounds.isEmpty()) return false;

        String id = actionId == null ? "" : actionId;
        String trigger = actionTrigger == null ? "" : actionTrigger;
        String name = actionName == null ? "" : actionName;

        // Strictly isolate gaze & head-follow to pure idle state + verified open-eye frontal frame
        boolean frontalIdle = isFrontalOpenIdleFrame(frame);
        boolean isIdleAction = "idle".equals(id) || name.contains("待机") || name.toLowerCase(java.util.Locale.ROOT).contains("live2d");
        boolean canGaze = eyeTrackingEnabled && !reduceMotion && !edge && !dragging
                && "idle".equals(id) && frontalIdle;

        boolean matchingLayers=false;
        boolean blinkEligible=naturalBlinkEnabled&&!reduceMotion&&!edge&&!dragging&&isIdleAction;
        if(canGaze||blinkEligible)matchingLayers=matchesBundledLayers(frame);
        boolean blinking=blink.update(nowMs,blinkEligible&&(matchingLayers||blink.matches(frame)||frontalIdle));
        if (canGaze) {
            updateGaze(nowMs, bounds, viewScreenX, viewScreenY, screenWidth, screenHeight);
            if (matchingLayers && (Math.abs(headX) > 0.01f || Math.abs(headY) > 0.01f)) {
                drawHarmoniousHeadAndEyes(canvas, bounds);
            } else {
                canvas.drawBitmap(frame, null, bounds, paint);
                if(!blink.draw(canvas,bounds,paint))drawBothEyes(canvas, frame, bounds);
            }
        } else {
            canvas.drawBitmap(frame, null, bounds, paint);
            blink.draw(canvas,bounds,paint);
        }

        boolean needsNextFrame = canGaze||blinking;

        if (expressionOverlayEnabled && !reduceMotion && !edge && !dragging) {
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
            } else if ("idle".equals(id) && isLateNight()) {
                drawSleepyZzz(canvas, bounds, nowMs);
                needsNextFrame = true;
            }
        }

        return needsNextFrame;
    }

    private void ensureLayers() {
        if (layersAttempted) return;
        layersAttempted = true;
        try {
            AssetManager assets = appContext.getAssets();
            headLayer = loadBitmap(assets, ASSET_DIR + "head.png");
            bodyLayer = loadBitmap(assets, ASSET_DIR + "body.png");
            if (headLayer != null && bodyLayer != null
                    && headLayer.getWidth() == bodyLayer.getWidth()
                    && headLayer.getHeight() == bodyLayer.getHeight()) {
                layerReference = Bitmap.createBitmap(headLayer.getWidth(), headLayer.getHeight(), Bitmap.Config.ARGB_8888);
                Canvas referenceCanvas = new Canvas(layerReference);
                referenceCanvas.drawBitmap(bodyLayer, 0f, 0f, paint);
                referenceCanvas.drawBitmap(headLayer, 0f, 0f, paint);
                layersReady = true;
            }
        } catch (RuntimeException | OutOfMemoryError ignored) {
            layersReady = false;
        }
        if (!layersReady) {
            release();
            layersAttempted = true; // Failed assets must not be re-decoded every draw.
        }
    }

    private boolean matchesBundledLayers(Bitmap frame) {
        ensureLayers();
        if (!layersReady) return false;
        // Eye colors/geometry do not prove character identity. Only an exact full-frame
        // match may replace the frame with this particular bundled head/body rig.
        return layerMatches.matches(frame, frame.getGenerationId(), () ->
                frame.getWidth() == layerReference.getWidth()
                && frame.getHeight() == layerReference.getHeight()
                && frame.sameAs(layerReference));
    }

    private void ensureIrises(Bitmap source) {
        int generation = source.getGenerationId();
        if (irisSource.get() == source && irisSourceGeneration == generation) return;
        recycleQuietly(leftIris);
        recycleQuietly(rightIris);
        leftIris = rightIris = null;
        irisSource = new WeakReference<>(source);
        irisSourceGeneration = generation;
        try {
            leftIris = extractIris(source, L_IRIS_X);
            rightIris = extractIris(source, R_IRIS_X);
        } catch (RuntimeException | OutOfMemoryError ignored) {
            recycleQuietly(leftIris);
            recycleQuietly(rightIris);
            leftIris = rightIris = null;
        }
    }

    private static Bitmap extractIris(Bitmap src, float normIrisX) {
        int w = src.getWidth(), h = src.getHeight();
        int rx = Math.max(2, Math.round(IRIS_RX * w) + 1);
        int ry = Math.max(2, Math.round(IRIS_RY * h) + 1);
        Bitmap out = Bitmap.createBitmap(rx * 2, ry * 2, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Path p = new Path();
        p.addOval(new RectF(1f, 1f, rx * 2f - 1f, ry * 2f - 1f), Path.Direction.CW);
        c.clipPath(p);
        float cx = normIrisX * w;
        float cy = EYE_Y * h;
        Rect srcR = new Rect(Math.round(cx - rx), Math.round(cy - ry), Math.round(cx + rx), Math.round(cy + ry));
        RectF dstR = new RectF(0f, 0f, rx * 2f, ry * 2f);
        c.drawBitmap(src, srcR, dstR, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    private void updateGaze(long nowMs, RectF bounds, int viewScreenX, int viewScreenY, float screenW, float screenH) {
        if (lastTickMs <= 0L) lastTickMs = nowMs;
        float dt = Math.min(0.05f, Math.max(0.008f, (nowMs - lastTickMs) / 1000f));
        lastTickMs = nowMs;

        float eyeScreenX = viewScreenX + bounds.left + bounds.width() * 0.50f;
        float eyeScreenY = viewScreenY + bounds.top + bounds.height() * EYE_Y;
        float normX = Math.max(160f, screenW * 0.28f);
        float normY = Math.max(200f, screenH * 0.28f);

        long gAt = globalTargetAtMs;
        if (!localOnly && activePointerDown && activePointerScreenX >= 0f) {
            targetGazeX = clamp((activePointerScreenX - eyeScreenX) / normX, -1f, 1f);
            targetGazeY = clamp((activePointerScreenY - eyeScreenY) / normY, -0.85f, 0.85f);
        } else if (!localOnly && gAt > 0L && nowMs >= gAt && (nowMs - gAt) < 650L && globalTargetScreenX >= 0f) {
            targetGazeX = clamp((globalTargetScreenX - eyeScreenX) / normX, -1f, 1f);
            targetGazeY = clamp((globalTargetScreenY - eyeScreenY) / normY, -0.85f, 0.85f);
        } else if (nowMs >= userGazeUntil) {
            // Finger released or Accessibility glance finished: smoothly return to default front-facing idle
            targetGazeX = 0f;
            targetGazeY = 0f;
        }

        float kEye = Math.min(1f, dt * GAZE_SPEED);
        float kHead = Math.min(1f, dt * (GAZE_SPEED * 0.42f));
        gazeX += (targetGazeX - gazeX) * kEye;
        gazeY += (targetGazeY - gazeY) * kEye;
        headX += (targetGazeX - headX) * kHead;
        headY += (targetGazeY - headY) * kHead;
    }

    private void drawHarmoniousHeadAndEyes(Canvas canvas, RectF bounds) {
        float bodyLeanDeg = headX * 1.25f * HEAD_FOLLOW_SCALE;
        float headTiltDeg = headX * 3.4f * HEAD_FOLLOW_SCALE;
        float headShiftX = headX * (2.4f / 384f) * bounds.width() * HEAD_FOLLOW_SCALE;
        float headShiftY = headY * (1.8f / 432f) * bounds.height() * HEAD_FOLLOW_SCALE;
        float headScaleX = 1f - Math.abs(headX) * 0.014f * HEAD_FOLLOW_SCALE;
        float headScaleY = 1f - headY * 0.010f * HEAD_FOLLOW_SCALE;

        float footX = bounds.left + bounds.width() * FOOT_X;
        float footY = bounds.top + bounds.height() * FOOT_Y;
        float neckX = bounds.left + bounds.width() * NECK_X;
        float neckY = bounds.top + bounds.height() * NECK_Y;

        int saveTorso = canvas.save();
        try {
            canvas.rotate(bodyLeanDeg, footX, footY);
            canvas.drawBitmap(bodyLayer, null, bounds, paint);

            int saveHead = canvas.save();
            try {
                canvas.translate(neckX + headShiftX, neckY + headShiftY);
                canvas.rotate(headTiltDeg);
                canvas.scale(headScaleX, headScaleY);
                canvas.translate(-neckX, -neckY);
                canvas.drawBitmap(headLayer, null, bounds, paint);
                if(!blink.draw(canvas,bounds,paint))drawBothEyes(canvas, headLayer, bounds);
            } finally {
                canvas.restoreToCount(saveHead);
            }
        } finally {
            canvas.restoreToCount(saveTorso);
        }
    }

    private void drawBothEyes(Canvas canvas, Bitmap eyeSource, RectF bounds) {
        if (Math.abs(gazeX) <= 0.03f && Math.abs(gazeY) <= 0.03f) return;
        ensureIrises(eyeSource);
        drawSingleEye(canvas, eyeSource, bounds, true);
        drawSingleEye(canvas, eyeSource, bounds, false);
    }

    private void drawSingleEye(Canvas canvas, Bitmap eyeSource, RectF bounds, boolean isLeft) {
        float sx = bounds.left + bounds.width() * (isLeft ? L_SCLERA_X : R_SCLERA_X);
        float sy = bounds.top + bounds.height() * (115.9f / 432f);
        float srx = bounds.width() * SCLERA_RX;
        float sry = bounds.height() * SCLERA_RY;

        float ix = bounds.left + bounds.width() * (isLeft ? L_IRIS_X : R_IRIS_X);
        float iy = bounds.top + bounds.height() * EYE_Y;

        float maxLeft = isLeft ? MAX_OUTER_X : MAX_INNER_X;
        float maxRight = isLeft ? MAX_INNER_X : MAX_OUTER_X;
        float dx = (gazeX < 0f ? gazeX * maxLeft : gazeX * maxRight) * bounds.width() * EYE_RANGE_SCALE;
        float dy = (gazeY < 0f ? gazeY * MAX_UP_Y : gazeY * MAX_DOWN_Y) * bounds.height() * EYE_RANGE_SCALE;

        int save = canvas.save();
        try {
            clipPath.reset();
            clipPath.addOval(sx - srx, sy - sry, sx + srx, sy + sry, Path.Direction.CW);
            canvas.clipPath(clipPath);

            // Soft hand-painted sclera gradient
            scleraPaint.setShader(new LinearGradient(
                    sx, sy - sry, sx, sy + sry,
                    new int[]{0xFFC8C4CF, 0xFFEBE8EE, 0xFFFAF8FA, 0xFFF4EFF2},
                    new float[]{0f, 0.28f, 0.65f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(sx - srx - 2f, sy - sry - 2f, sx + srx + 2f, sy + sry + 2f, scleraPaint);

            // Clean isolated circular iris
            Bitmap irisBmp = isLeft ? leftIris : rightIris;
            if (irisBmp != null && !irisBmp.isRecycled()) {
                float drawW = (irisBmp.getWidth() / (float) eyeSource.getWidth()) * bounds.width();
                float drawH = (irisBmp.getHeight() / (float) eyeSource.getHeight()) * bounds.height();
                dstRect.set(ix - drawW * 0.5f + dx, iy - drawH * 0.5f + dy,
                        ix + drawW * 0.5f + dx, iy + drawH * 0.5f + dy);
                canvas.drawBitmap(irisBmp, null, dstRect, paint);
            } else {
                float irx = bounds.width() * IRIS_RX;
                float iry = bounds.height() * IRIS_RY;
                int fw = eyeSource.getWidth(), fh = eyeSource.getHeight();
                float nx = isLeft ? L_IRIS_X : R_IRIS_X;
                srcRect.set(Math.max(0, Math.round((nx - IRIS_RX) * fw)),
                        Math.max(0, Math.round((EYE_Y - IRIS_RY) * fh)),
                        Math.min(fw, Math.round((nx + IRIS_RX) * fw)),
                        Math.min(fh, Math.round((EYE_Y + IRIS_RY) * fh)));
                dstRect.set(ix - irx + dx, iy - iry + dy, ix + irx + dx, iy + iry + dy);
                canvas.drawBitmap(eyeSource, srcRect, dstRect, paint);
            }

            // Soft upper-eyelid shadow so iris naturally tucks under eyelashes
            scleraPaint.setShader(new LinearGradient(
                    sx, sy - sry, sx, sy - sry * 0.25f,
                    0x6B2A1826, 0x002A1826, Shader.TileMode.CLAMP));
            canvas.drawRect(sx - srx - 2f, sy - sry - 2f, sx + srx + 2f, sy - sry * 0.15f, scleraPaint);
            scleraPaint.setShader(null);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    /**
     * Three-point anatomical verification (dark upper eyelash + bright sclera + blue iris)
     * so blinking frames or non-frontal actions never trigger eye tracking.
     */
    private static boolean isFrontalOpenIdleFrame(Bitmap frame) {
        int w = frame.getWidth(), h = frame.getHeight();
        if (w < 64 || h < 64) return false;
        return hasEyeSignature(frame, w, h, L_IRIS_X, L_SCLERA_X - 0.025f)
                && hasEyeSignature(frame, w, h, R_IRIS_X, R_SCLERA_X + 0.025f);
    }

    private static boolean hasEyeSignature(Bitmap bmp, int w, int h, float irisNx, float scleraNx) {
        // 1. Blue iris center
        int ix = Math.round(w * irisNx), iy = Math.round(h * EYE_Y);
        int blueHits = 0;
        for (int dy = -2; dy <= 2; dy += 2) {
            for (int dx = -2; dx <= 2; dx += 2) {
                int c = bmp.getPixel(clampInt(ix + dx, 0, w - 1), clampInt(iy + dy, 0, h - 1));
                if (Color.alpha(c) < 180) continue;
                if (Color.blue(c) > Color.red(c) + 24 && Color.blue(c) > 95) blueHits++;
            }
        }
        if (blueHits < 2) return false;

        // 2. Dark upper eyelash directly above iris (~y=105/432)
        int lashY = clampInt(Math.round(h * (105f / 432f)), 0, h - 1);
        int lashColor = bmp.getPixel(clampInt(ix, 0, w - 1), lashY);
        if (Color.alpha(lashColor) < 180 || Color.red(lashColor) > 125 || Color.green(lashColor) > 115) return false;

        // 3. Bright outer sclera pixel
        int sx = clampInt(Math.round(w * scleraNx), 0, w - 1);
        int sc = bmp.getPixel(sx, clampInt(iy, 0, h - 1));
        return Color.alpha(sc) >= 180 && Color.red(sc) >= 180 && Color.green(sc) >= 175 && Color.blue(sc) >= 175;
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

    void release() {
        blink.release();
        layersReady = false;
        layersAttempted = false;
        recycleQuietly(leftIris);
        recycleQuietly(rightIris);
        recycleQuietly(headLayer);
        recycleQuietly(bodyLayer);
        recycleQuietly(layerReference);
        layerReference = null;
        layerMatches.clear();
        irisSource.clear();
        irisSourceGeneration = 0;
        leftIris = null;
        rightIris = null;
        headLayer = null;
        bodyLayer = null;
    }

    private static Bitmap loadBitmap(AssetManager assets, String path) {
        try (InputStream in = assets.open(path)) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException | OutOfMemoryError ignored) {
            return null;
        }
    }

    private static void recycleQuietly(Bitmap bmp) {
        if (bmp != null && !bmp.isRecycled()) bmp.recycle();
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

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
