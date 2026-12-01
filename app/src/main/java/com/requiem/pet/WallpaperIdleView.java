package com.requiem.pet;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.io.IOException;
import java.io.InputStream;

/** Built-in idle character for wallpaper when no imported idle exists. Only moving gaze schedules further frames. */
final class WallpaperIdleView extends View {
        private static final float EYE_RANGE_SCALE = 1.24f;
        private static final float HEAD_FOLLOW_SCALE = 0.89f;
        private static final float GAZE_SPEED = 20.0f;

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

        private static final float NECK_X = 192.0f / 384f;
        private static final float NECK_Y = 152.0f / 432f;
        private static final float FOOT_X = 0.50f;
        private static final float FOOT_Y = 0.94f;


    private final NaturalBlink blink;
    long blinkDelay(long now){return blink.delay(now);}
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint scleraPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF petBounds = new RectF(), dstRect = new RectF();
    private Bitmap headLayer, bodyLayer, leftIris, rightIris;
    private float gazeX, gazeY, headX, headY;
    private float targetScreenX, targetScreenY;
    private long targetUntil, lastTickMs;
    private int scale = 100,positionX=50,positionY=54;
    void position(int x,int y){positionX=WallpaperLayout.percent(x);positionY=WallpaperLayout.percent(y);}

    WallpaperIdleView(Context context) {
        super(context);
        blink=new NaturalBlink(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
        setClickable(false);
        AssetManager assets = context.getAssets();
        try {
            headLayer = decodeAsset(assets, "live-pet/head.png");
            bodyLayer = decodeAsset(assets, "live-pet/body.png");
            if (headLayer != null && bodyLayer != null) {
                leftIris = extractIris(headLayer, L_IRIS_X);
                rightIris = extractIris(headLayer, R_IRIS_X);
            }
        } catch (RuntimeException | OutOfMemoryError unavailable) { release(); }
    }

    boolean headHit(float x, float y) {
        if(headLayer==null||headLayer.isRecycled()||!petBounds.contains(x,y)||y>=petBounds.top+petBounds.height()*.42f)return false;
        int px=Math.min(headLayer.getWidth()-1,Math.max(0,(int)((x-petBounds.left)/petBounds.width()*headLayer.getWidth())));
        int py=Math.min(headLayer.getHeight()-1,Math.max(0,(int)((y-petBounds.top)/petBounds.height()*headLayer.getHeight())));
        return Color.alpha(headLayer.getPixel(px,py))>=32;
    }
    boolean bodyHit(float x, float y) {
        if(bodyLayer==null||bodyLayer.isRecycled()||!petBounds.contains(x,y)||y<petBounds.top+petBounds.height()*.42f)return false;
        int px=Math.min(bodyLayer.getWidth()-1,Math.max(0,(int)((x-petBounds.left)/petBounds.width()*bodyLayer.getWidth())));
        int py=Math.min(bodyLayer.getHeight()-1,Math.max(0,(int)((y-petBounds.top)/petBounds.height()*bodyLayer.getHeight())));
        return Color.alpha(bodyLayer.getPixel(px,py))>=32;
    }
    boolean ready() { return headLayer != null && bodyLayer != null; }
    void scale(int value) { int next=Math.max(50,Math.min(150,value));if(next!=scale){scale=next;invalidate();} }
    void gaze(float x, float y) {
        targetScreenX = x;
        targetScreenY = y;
        targetUntil = SystemClock.uptimeMillis() + 850L;
        postInvalidateOnAnimation();
    }
    void resetGaze() { blink.reset(); targetUntil = 0L; lastTickMs = 0L; gazeX = gazeY = headX = headY = 0f; }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!ready() || getWidth() <= 0 || getHeight() <= 0) return;
        long now = SystemClock.uptimeMillis();
        float dt = lastTickMs == 0L ? .016f : Math.min(.05f, Math.max(.008f, (now - lastTickMs) / 1000f));
        lastTickMs = now;
        float w = getWidth(), h = getHeight();
        float petW = Math.min(w * .72f, h * .42f * (384f / 432f)) * scale / 100f;
        float petH = petW * 432f / 384f;
        float x = WallpaperLayout.position(w,positionX)-petW*.5f, y = WallpaperLayout.position(h,positionY)-petH*.5f;
        petBounds.set(x, y, x + petW, y + petH);
        float tx = 0f, ty = 0f;
        PetRepository repository = PetRepository.get(getContext());
        if (repository.eyeTracking() && !repository.reduceMotion() && now < targetUntil) {
            tx = clamp((targetScreenX - petBounds.centerX()) / Math.max(160f, w * .30f), -1f, 1f);
            ty = clamp((targetScreenY - (y + petH * EYE_Y)) / Math.max(200f, h * .28f), -.85f, .85f);
        }
        float kEye = Math.min(1f, dt * GAZE_SPEED), kHead = Math.min(1f, dt * GAZE_SPEED * .42f);
        gazeX += (tx - gazeX) * kEye; gazeY += (ty - gazeY) * kEye;
        headX += (tx - headX) * kHead; headY += (ty - headY) * kHead;
        blink.update(now,repository.naturalBlink()&&!repository.reduceMotion());
        drawPet(canvas, petBounds);
        if (now < targetUntil || Math.abs(gazeX - tx) > .005f || Math.abs(gazeY - ty) > .005f
                || Math.abs(headX - tx) > .005f || Math.abs(headY - ty) > .005f) postInvalidateOnAnimation();
    }

        private void drawPet(Canvas canvas, RectF bounds) {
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
                    if (!blink.draw(canvas,bounds,paint)&&(Math.abs(gazeX) > 0.02f || Math.abs(gazeY) > 0.02f)) {
                        drawSingleEye(canvas, bounds, true);
                        drawSingleEye(canvas, bounds, false);
                    }
                } finally {
                    canvas.restoreToCount(saveHead);
                }
            } finally {
                canvas.restoreToCount(saveTorso);
            }
        }

        private void drawSingleEye(Canvas canvas, RectF bounds, boolean isLeft) {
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

                scleraPaint.setShader(new LinearGradient(
                        sx, sy - sry, sx, sy + sry,
                        new int[]{0xFFC8C4CF, 0xFFEBE8EE, 0xFFFAF8FA, 0xFFF4EFF2},
                        new float[]{0f, 0.28f, 0.65f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawRect(sx - srx - 2f, sy - sry - 2f, sx + srx + 2f, sy + sry + 2f, scleraPaint);

                Bitmap irisBmp = isLeft ? leftIris : rightIris;
                if (irisBmp != null && !irisBmp.isRecycled()) {
                    float drawW = (irisBmp.getWidth() / 384f) * bounds.width();
                    float drawH = (irisBmp.getHeight() / 432f) * bounds.height();
                    dstRect.set(ix - drawW * 0.5f + dx, iy - drawH * 0.5f + dy,
                            ix + drawW * 0.5f + dx, iy + drawH * 0.5f + dy);
                    canvas.drawBitmap(irisBmp, null, dstRect, paint);
                }

                scleraPaint.setShader(new LinearGradient(
                        sx, sy - sry, sx, sy - sry * 0.25f,
                        0x6B2A1826, 0x002A1826, Shader.TileMode.CLAMP));
                canvas.drawRect(sx - srx - 2f, sy - sry - 2f, sx + srx + 2f, sy - sry * 0.15f, scleraPaint);
                scleraPaint.setShader(null);
            } finally {
                canvas.restoreToCount(save);
            }
        }

        private Bitmap extractIris(Bitmap src, float normIrisX) {
            int w = src.getWidth(), h = src.getHeight();
            int rx = Math.max(2, Math.round(IRIS_RX * w) + 1);
            int ry = Math.max(2, Math.round(IRIS_RY * h) + 1);
            Bitmap out = Bitmap.createBitmap(rx * 2, ry * 2, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Path p = new Path();
            p.addOval(new RectF(1f, 1f, rx * 2f - 1f, ry * 2f - 1f), Path.Direction.CW);
            c.clipPath(p);
            float cx = normIrisX * w, cy = EYE_Y * h;
            Rect srcR = new Rect(Math.round(cx - rx), Math.round(cy - ry), Math.round(cx + rx), Math.round(cy + ry));
            c.drawBitmap(src, srcR, new RectF(0f, 0f, rx * 2f, ry * 2f), new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
            return out;
        }

        private Bitmap decodeAsset(AssetManager assets, String path) {
            try (InputStream in = assets.open(path)) {
                return BitmapFactory.decodeStream(in);
            } catch (IOException | OutOfMemoryError ignored) {
                return null;
            }
        }


    void release() {
        blink.release();
        for (Bitmap b : new Bitmap[]{headLayer, bodyLayer, leftIris, rightIris})
            if (b != null && !b.isRecycled()) b.recycle();
        headLayer = bodyLayer = leftIris = rightIris = null;
    }
    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
}
