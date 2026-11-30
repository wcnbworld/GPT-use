package com.requiem.pet;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;

/**
 * Native 60fps Live2D-like layered character renderer.
 * Drives breathing, organic blinking, TTS lip-sync, idle head sway,
 * and damped spring physics on tap/drag using pre-split transparent layers.
 */
final class LivePetRig {
    private static final String ASSET_DIR = "live-pet/";
    // Neck pivot normalized in 384x432 source coordinates (x=192, y=155).
    private static final float NECK_X = 192f / 384f;
    private static final float NECK_Y = 155f / 432f;

    private final Context appContext;
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Random random = new Random();

    private Bitmap body;
    private Bitmap headOpen;
    private Bitmap headBlink;
    private Bitmap headTalk;
    private Bitmap headBlinkTalk;
    private Bitmap hitComposite;
    private boolean loadAttempted;
    private boolean ready;

    // Blink scheduler state
    private long nextBlinkAt;
    private long blinkEndAt;
    private boolean pendingDoubleBlink;

    // Spring-damped impulse state (head tilt & squash-stretch bounce)
    private long lastTickMs;
    private float springTilt;
    private float springTiltVel;
    private float springBounce;
    private float springBounceVel;

    LivePetRig(Context context) {
        this.appContext = context.getApplicationContext();
    }

    boolean ensureLoaded() {
        if (ready && body != null && !body.isRecycled()) return true;
        if (loadAttempted) return false;
        loadAttempted = true;
        AssetManager assets = appContext.getAssets();
        Bitmap b = loadBitmap(assets, ASSET_DIR + "body.png");
        Bitmap ho = loadBitmap(assets, ASSET_DIR + "head_open.png");
        Bitmap hb = loadBitmap(assets, ASSET_DIR + "head_blink.png");
        Bitmap ht = loadBitmap(assets, ASSET_DIR + "head_talk.png");
        Bitmap hbt = loadBitmap(assets, ASSET_DIR + "head_blink_talk.png");
        if (b == null || ho == null) {
            recycleQuietly(b);
            recycleQuietly(ho);
            recycleQuietly(hb);
            recycleQuietly(ht);
            recycleQuietly(hbt);
            return false;
        }
        body = b;
        headOpen = ho;
        headBlink = hb != null ? hb : ho;
        headTalk = ht != null ? ht : ho;
        headBlinkTalk = hbt != null ? hbt : headTalk;
        hitComposite = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(hitComposite);
        c.drawBitmap(body, 0f, 0f, null);
        c.drawBitmap(headOpen, 0f, 0f, null);
        ready = true;
        return true;
    }

    int width() { return body != null ? body.getWidth() : 384; }
    int height() { return body != null ? body.getHeight() : 432; }
    Bitmap hitBitmap() { return hitComposite != null && !hitComposite.isRecycled() ? hitComposite : null; }

    /** Trigger a lively spring head-tilt and squash-stretch bounce on tap/interaction. */
    void impulse(float tiltDeg, float bounce) {
        springTiltVel += tiltDeg * 8.5f;
        springBounceVel += bounce * 9.0f;
    }

    void draw(Canvas canvas, RectF bounds, long nowMs, boolean speaking, boolean dragging, boolean walking, boolean reduceMotion) {
        if (!ensureLoaded() || bounds.isEmpty()) return;

        // Advance spring physics (capped dt for stability)
        if (lastTickMs <= 0L) lastTickMs = nowMs;
        float dt = Math.min(0.05f, Math.max(0f, (nowMs - lastTickMs) / 1000f));
        lastTickMs = nowMs;
        if (!reduceMotion && dt > 0f) {
            float kTilt = 95f, dTilt = 11f;
            springTiltVel += (-kTilt * springTilt - dTilt * springTiltVel) * dt;
            springTilt += springTiltVel * dt;
            if (Math.abs(springTilt) > 12f) springTilt = Math.copySign(12f, springTilt);

            float kBounce = 120f, dBounce = 13f;
            springBounceVel += (-kBounce * springBounce - dBounce * springBounceVel) * dt;
            springBounce += springBounceVel * dt;
            if (Math.abs(springBounce) > 0.10f) springBounce = Math.copySign(0.10f, springBounce);
        } else if (reduceMotion) {
            springTilt = 0f; springTiltVel = 0f;
            springBounce = 0f; springBounceVel = 0f;
        }

        // Update organic blink state
        boolean blinking = false;
        if (!reduceMotion) {
            if (nextBlinkAt == 0L) {
                nextBlinkAt = nowMs + 2200L + random.nextInt(2600);
            }
            if (nowMs >= nextBlinkAt && nowMs < blinkEndAt) {
                blinking = true;
            } else if (nowMs >= nextBlinkAt && blinkEndAt < nextBlinkAt) {
                blinkEndAt = nowMs + 135L;
                blinking = true;
            } else if (nowMs >= blinkEndAt && blinkEndAt >= nextBlinkAt) {
                if (pendingDoubleBlink) {
                    pendingDoubleBlink = false;
                    nextBlinkAt = nowMs + 150L;
                } else {
                    pendingDoubleBlink = random.nextFloat() < 0.22f;
                    nextBlinkAt = nowMs + 2600L + random.nextInt(3000);
                }
            }
        }

        // Rhythmic lip-sync mouth state while speaking
        boolean mouthOpen = false;
        if (speaking && !reduceMotion) {
            double wave = Math.sin(nowMs * 0.022) + 0.55 * Math.sin(nowMs * 0.037 + 1.1);
            mouthOpen = wave > -0.05;
        } else if (speaking) {
            mouthOpen = true;
        }

        Bitmap head = blinking
                ? (mouthOpen ? headBlinkTalk : headBlink)
                : (mouthOpen ? headTalk : headOpen);

        // Compute breathing, idle sway, drag/walk motion
        float tSec = nowMs / 1000f;
        float breath = reduceMotion ? 0f : (float) Math.sin(tSec * (2.0 * Math.PI / 3.4));
        float bodyScaleY = 1f + breath * 0.015f - springBounce;
        float bodyScaleX = 1f - breath * 0.007f + springBounce * 0.65f;

        float walkTilt = (!reduceMotion && walking) ? (float) Math.sin(tSec * 9.5) * 3.8f : 0f;
        float walkBob = (!reduceMotion && walking) ? -Math.abs((float) Math.sin(tSec * 9.5)) * bounds.height() * 0.022f : 0f;
        float dragTilt = (!reduceMotion && dragging) ? (float) Math.sin(tSec * 7.0) * 5.2f : 0f;

        float idleHeadTilt = reduceMotion ? 0f : (float) Math.sin(tSec * (2.0 * Math.PI / 5.2)) * 2.6f;
        float talkNod = (!reduceMotion && speaking) ? (float) Math.sin(tSec * 8.0) * 1.4f : 0f;
        float totalHeadTilt = idleHeadTilt + springTilt + talkNod + (dragging ? dragTilt * 0.6f : 0f);
        float headBobY = reduceMotion ? 0f : (float) (-Math.sin(tSec * (2.0 * Math.PI / 3.4) - 0.55) * bounds.height() * 0.006f);

        float footPivotX = bounds.centerX();
        float footPivotY = bounds.top + bounds.height() * 0.96f;
        float neckPivotX = bounds.left + bounds.width() * NECK_X;
        float neckPivotY = bounds.top + bounds.height() * NECK_Y;

        int saveAll = canvas.save();
        try {
            if (walkBob != 0f) canvas.translate(0f, walkBob);
            if (walkTilt != 0f || dragTilt != 0f) {
                canvas.rotate(walkTilt + dragTilt * 0.5f, footPivotX, footPivotY);
            }
            // Body breathing & bounce around feet
            canvas.scale(bodyScaleX, bodyScaleY, footPivotX, footPivotY);
            canvas.drawBitmap(body, null, bounds, bitmapPaint);

            // Head articulated independently around neck pivot
            int saveHead = canvas.save();
            try {
                canvas.translate(0f, headBobY);
                canvas.rotate(totalHeadTilt, neckPivotX, neckPivotY);
                canvas.drawBitmap(head, null, bounds, bitmapPaint);
            } finally {
                canvas.restoreToCount(saveHead);
            }
        } finally {
            canvas.restoreToCount(saveAll);
        }
    }

    void release() {
        ready = false;
        loadAttempted = false;
        recycleQuietly(hitComposite);
        recycleQuietly(headBlinkTalk);
        recycleQuietly(headTalk);
        recycleQuietly(headBlink);
        recycleQuietly(headOpen);
        recycleQuietly(body);
        hitComposite = null;
        headBlinkTalk = null;
        headTalk = null;
        headBlink = null;
        headOpen = null;
        body = null;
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
}
