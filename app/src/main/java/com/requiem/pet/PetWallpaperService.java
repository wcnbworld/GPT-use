package com.requiem.pet;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * Full-screen interactive Live2D-like desktop wallpaper.
 * - Supports page-aware display (rightmost page / leftmost page / all pages) via onOffsetsChanged(),
 *   showing the user's own static photo on other home screen pages and smoothly revealing
 *   the full-screen interactive pet on the dedicated page.
 * - Tracks real-time finger down/move across the entire desktop at 60fps via onTouchEvent()
 *   and returns smoothly to front-facing idle on finger release.
 */
public final class PetWallpaperService extends WallpaperService {
    static final String OTHER_BG_FILENAME = "wallpaper_other_bg.jpg";
    private static volatile PetEngine activeEngine;
    private static volatile float a11yPageRatio = -1f;
    private static volatile Boolean a11yBlankPage = null;

    static File otherBgFile(Context context) {
        return new File(context.getApplicationContext().getFilesDir(), OTHER_BG_FILENAME);
    }

    static void updateLauncherPageFromAccessibility(float ratio, Boolean blankPage) {
        boolean changed = false;
        if (ratio >= 0f && ratio <= 1f) {
            if (Math.abs(ratio - a11yPageRatio) > 0.01f) changed = true;
            a11yPageRatio = ratio;
        }
        if (blankPage != null) {
            if (a11yBlankPage == null || a11yBlankPage.booleanValue() != blankPage.booleanValue()) changed = true;
            a11yBlankPage = blankPage;
        }
        if (changed) {
            PetEngine eng = activeEngine;
            if (eng != null) eng.onExternalPageUpdate();
        }
    }

    @Override
    public Engine onCreateEngine() {
        return new PetEngine();
    }

    private final class PetEngine extends Engine {
        private static final float EYE_RANGE_SCALE = 1.24f;
        private static final float HEAD_FOLLOW_SCALE = 0.89f;
        private static final float GAZE_SPEED = 20.0f;

        private static final float L_SCLERA_X = 166.5f / 384f;
        private static final float R_SCLERA_X = 214.5f / 384f;
        private static final float EYE_Y = 115.0f / 432f;
        private static final float SCLERA_RX = 10.8f / 384f;
        private static final float SCLERA_RY = 7.4f / 432f;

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

        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint layerPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint scleraPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF petBounds = new RectF();
        private final RectF dstRect = new RectF();

        private Bitmap headLayer;
        private Bitmap bodyLayer;
        private Bitmap leftIris;
        private Bitmap rightIris;
        private Bitmap dayScene;
        private Bitmap nightScene;
        private Bitmap otherBg;
        private long otherBgLastModified = -1L;

        private boolean visible;
        private boolean forceDrawOnce;
        private int surfaceW, surfaceH;
        private float xOffset = 1.0f;
        private float minXOffset = 1.0f;
        private float maxXOffset = 0.0f;
        private boolean scrollableLauncher;
        private float displayAlpha = 1.0f;

        private boolean pointerDown;
        private float pointerX, pointerY;
        private float gazeX, gazeY, headX, headY;
        private float targetGazeX, targetGazeY;
        private long lastTickMs;

        private final Runnable frameLoop = new Runnable() {
            @Override
            public void run() {
                if (!visible && !forceDrawOnce) return;
                forceDrawOnce = false;
                boolean keepAnimating = drawFrame();
                if (keepAnimating && visible) {
                    handler.postDelayed(this, 16L);
                }
            }
        };

        @Override
        public void onCreate(SurfaceHolder surfaceHolder) {
            super.onCreate(surfaceHolder);
            setTouchEventsEnabled(true);
            setOffsetNotificationsEnabled(true);
            if (!isPreview()) activeEngine = this;
            loadAssets();
            displayAlpha = targetPageAlpha();
        }

        void onExternalPageUpdate() {
            forceDrawOnce = true;
            scheduleDraw();
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            forceDrawOnce = true;
            scheduleDraw();
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            surfaceW = width;
            surfaceH = height;
            forceDrawOnce = true;
            scheduleDraw();
        }

        @Override
        public void onSurfaceRedrawNeeded(SurfaceHolder holder) {
            super.onSurfaceRedrawNeeded(holder);
            forceDrawOnce = true;
            scheduleDraw();
        }

        @Override
        public void onVisibilityChanged(boolean isVisible) {
            visible = isVisible;
            handler.removeCallbacks(frameLoop);
            if (visible) {
                reloadOtherBgIfChanged();
                lastTickMs = SystemClock.uptimeMillis();
                scheduleDraw();
            } else {
                pointerDown = false;
                targetGazeX = 0f;
                targetGazeY = 0f;
            }
        }

        @Override
        public void onOffsetsChanged(float xOff, float yOff, float xStep, float yStep, int xPixelOffset, int yPixelOffset) {
            float clamped = clamp(xOff, 0f, 1f);
            xOffset = clamped;
            if (clamped < minXOffset) minXOffset = clamped;
            if (clamped > maxXOffset) maxXOffset = clamped;
            // Detect multi-page scrolling via either valid xStep OR observed xOffset movement
            // (MIUI/HyperOS often sends xStep=0 even when wallpaper scrolling is enabled and xOff moves)
            if ((xStep > 0.01f && xStep < 0.99f) || (maxXOffset - minXOffset > 0.05f)) {
                scrollableLauncher = true;
            }
            forceDrawOnce = true;
            scheduleDraw();
        }

        @Override
        public void onTouchEvent(MotionEvent event) {
            if (event == null) return;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                pointerDown = true;
                pointerX = event.getX();
                pointerY = event.getY();
                if (visible) scheduleDraw();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                pointerDown = false;
                if (visible) scheduleDraw();
            }
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            visible = false;
            handler.removeCallbacks(frameLoop);
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onDestroy() {
            visible = false;
            if (activeEngine == this) activeEngine = null;
            handler.removeCallbacks(frameLoop);
            releaseAssets();
            super.onDestroy();
        }

        private void scheduleDraw() {
            handler.removeCallbacks(frameLoop);
            handler.post(frameLoop);
        }

        private void loadAssets() {
            AssetManager assets = getAssets();
            headLayer = decodeAsset(assets, "live-pet/head.png");
            bodyLayer = decodeAsset(assets, "live-pet/body.png");
            if (headLayer != null) {
                leftIris = extractIris(headLayer, L_IRIS_X);
                rightIris = extractIris(headLayer, R_IRIS_X);
            }
            dayScene = decodeResourceSafe(R.drawable.widget_day_scene);
            nightScene = decodeResourceSafe(R.drawable.widget_night_scene);
            reloadOtherBgIfChanged();
        }

        private void reloadOtherBgIfChanged() {
            File file = otherBgFile(PetWallpaperService.this);
            if (!file.isFile()) {
                if (otherBg != null) {
                    recycleQuietly(otherBg);
                    otherBg = null;
                    otherBgLastModified = -1L;
                }
                return;
            }
            long mod = file.lastModified();
            if (otherBg != null && !otherBg.isRecycled() && mod == otherBgLastModified) return;
            recycleQuietly(otherBg);
            otherBg = null;
            try {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(file.getPath(), opts);
                int maxSide = Math.max(opts.outWidth, opts.outHeight);
                int sample = 1;
                while (maxSide / sample > 1920) sample *= 2;
                BitmapFactory.Options dec = new BitmapFactory.Options();
                dec.inSampleSize = sample;
                otherBg = BitmapFactory.decodeFile(file.getPath(), dec);
                otherBgLastModified = mod;
            } catch (RuntimeException | OutOfMemoryError ignored) {
                otherBg = null;
            }
        }

        private float targetPageAlpha() {
            if (isPreview()) return 1f;
            SharedPreferences prefs = getSharedPreferences("requiem", MODE_PRIVATE);
            String mode = prefs.getString("wallpaperPageMode", "right");
            if ("all".equals(mode)) return 1f;
            if (scrollableLauncher) {
                float span = maxXOffset - minXOffset;
                float norm = span > 0.05f ? clamp((xOffset - minXOffset) / span, 0f, 1f) : xOffset;
                if ("left".equals(mode)) return smoothstep(0.45f, 0.08f, norm);
                return smoothstep(0.55f, 0.92f, norm);
            }
            // Fallback for MIUI/HyperOS stock launcher via Accessibility page detection:
            // prioritize explicit blank-page detection (empty dedicated page = pet, icon pages = static wallpaper),
            // and fall back to Accessibility scroll/page-indicator ratio if available.
            Boolean blank = a11yBlankPage;
            if (blank != null) {
                return blank ? 1f : 0f;
            }
            float ratio = a11yPageRatio;
            if (ratio >= 0f && ratio <= 1f) {
                if ("left".equals(mode)) return smoothstep(0.45f, 0.08f, ratio);
                return smoothstep(0.55f, 0.92f, ratio);
            }
            return 1f;
        }

        private boolean drawFrame() {
            SurfaceHolder holder = getSurfaceHolder();
            if (holder == null) return false;
            Canvas canvas = null;
            try {
                canvas = holder.lockCanvas();
                if (canvas == null) return false;
                int w = canvas.getWidth(), h = canvas.getHeight();
                if (w <= 0 || h <= 0) return false;
                surfaceW = w;
                surfaceH = h;

                long nowMs = SystemClock.uptimeMillis();
                if (lastTickMs <= 0L) lastTickMs = nowMs;
                float dt = Math.min(0.05f, Math.max(0.008f, (nowMs - lastTickMs) / 1000f));
                lastTickMs = nowMs;
                float targetAlpha = targetPageAlpha();
                if (scrollableLauncher || isPreview()) {
                    displayAlpha = targetAlpha;
                } else {
                    float kAlpha = Math.min(1f, dt * 12.0f);
                    displayAlpha += (targetAlpha - displayAlpha) * kAlpha;
                    if (Math.abs(targetAlpha - displayAlpha) < 0.01f) displayAlpha = targetAlpha;
                }
                float alpha = displayAlpha;

                // Compute centered full-screen pet bounds (384:432 aspect ratio)
                float petW = Math.min(w * 0.72f, h * 0.42f * (384f / 432f));
                float petH = petW * (432f / 384f);
                float petX = (w - petW) * 0.5f;
                float petY = h * 0.54f - petH * 0.5f;
                petBounds.set(petX, petY, petX + petW, petY + petH);

                if (pointerDown && alpha > 0.25f) {
                    float eyeX = petBounds.left + petBounds.width() * 0.50f;
                    float eyeY = petBounds.top + petBounds.height() * EYE_Y;
                    float normX = Math.max(160f, w * 0.30f);
                    float normY = Math.max(200f, h * 0.28f);
                    targetGazeX = clamp((pointerX - eyeX) / normX, -1f, 1f);
                    targetGazeY = clamp((pointerY - eyeY) / normY, -0.85f, 0.85f);
                } else {
                    targetGazeX = 0f;
                    targetGazeY = 0f;
                }

                float kEye = Math.min(1f, dt * GAZE_SPEED);
                float kHead = Math.min(1f, dt * (GAZE_SPEED * 0.42f));
                gazeX += (targetGazeX - gazeX) * kEye;
                gazeY += (targetGazeY - gazeY) * kEye;
                headX += (targetGazeX - headX) * kHead;
                headY += (targetGazeY - headY) * kHead;

                boolean day = WidgetTheme.day(System.currentTimeMillis(), java.time.ZoneId.systemDefault());
                Bitmap scene = day ? dayScene : nightScene;

                // 1. Draw "other pages" static wallpaper backdrop if alpha < 1
                if (alpha < 0.999f) {
                    if (otherBg != null && !otherBg.isRecycled()) {
                        drawCenterCrop(canvas, otherBg, w, h, 255);
                    } else if (scene != null && !scene.isRecycled()) {
                        drawCenterCrop(canvas, scene, w, h, 255);
                    } else {
                        canvas.drawColor(day ? 0xFFE8F1EA : 0xFF1A2838);
                    }
                }

                // 2. Draw full-screen pet scene + interactive character with page cross-fade alpha
                if (alpha > 0.005f) {
                    int aInt = Math.round(alpha * 255f);
                    if (scene != null && !scene.isRecycled()) {
                        drawCenterCrop(canvas, scene, w, h, aInt);
                    } else if (alpha >= 0.999f) {
                        canvas.drawColor(day ? 0xFFE8F1EA : 0xFF1A2838);
                    }

                    if (headLayer != null && !headLayer.isRecycled() && bodyLayer != null && !bodyLayer.isRecycled()) {
                        int saveLayer = alpha < 0.995f ? canvas.saveLayerAlpha(0, 0, w, h, aInt) : canvas.save();
                        try {
                            drawPet(canvas, petBounds);
                        } finally {
                            canvas.restoreToCount(saveLayer);
                        }
                    }
                }

                boolean moving = pointerDown
                        || Math.abs(displayAlpha - targetAlpha) > 0.008f
                        || Math.abs(gazeX - targetGazeX) > 0.005f
                        || Math.abs(gazeY - targetGazeY) > 0.005f
                        || Math.abs(headX - targetGazeX) > 0.005f
                        || Math.abs(headY - targetGazeY) > 0.005f;
                return moving;
            } catch (RuntimeException ignored) {
                return false;
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas);
                    } catch (RuntimeException ignored) {}
                }
            }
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
                    if (Math.abs(gazeX) > 0.02f || Math.abs(gazeY) > 0.02f) {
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
            float sy = bounds.top + bounds.height() * EYE_Y;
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

        private void drawCenterCrop(Canvas canvas, Bitmap bmp, int w, int h, int alpha) {
            float bw = bmp.getWidth(), bh = bmp.getHeight();
            if (bw <= 0 || bh <= 0) return;
            float scale = Math.max(w / bw, h / bh);
            float dw = bw * scale, dh = bh * scale;
            float left = (w - dw) * 0.5f, top = (h - dh) * 0.5f;
            layerPaint.setAlpha(alpha);
            dstRect.set(left, top, left + dw, top + dh);
            canvas.drawBitmap(bmp, null, dstRect, layerPaint);
            layerPaint.setAlpha(255);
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

        private Bitmap decodeResourceSafe(int resId) {
            try {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeResource(getResources(), resId, opts);
                int maxSide = Math.max(opts.outWidth, opts.outHeight);
                int sample = 1;
                while (maxSide / sample > 1920) sample *= 2;
                BitmapFactory.Options dec = new BitmapFactory.Options();
                dec.inSampleSize = sample;
                return BitmapFactory.decodeResource(getResources(), resId, dec);
            } catch (RuntimeException | OutOfMemoryError ignored) {
                return null;
            }
        }

        private void releaseAssets() {
            recycleQuietly(leftIris);
            recycleQuietly(rightIris);
            recycleQuietly(headLayer);
            recycleQuietly(bodyLayer);
            recycleQuietly(dayScene);
            recycleQuietly(nightScene);
            recycleQuietly(otherBg);
            leftIris = rightIris = headLayer = bodyLayer = dayScene = nightScene = otherBg = null;
        }

        private void recycleQuietly(Bitmap b) {
            if (b != null && !b.isRecycled()) b.recycle();
        }

        private float smoothstep(float edge0, float edge1, float x) {
            if (Math.abs(edge1 - edge0) < 0.0001f) return x >= edge1 ? 1f : 0f;
            float t = clamp((x - edge0) / (edge1 - edge0), 0f, 1f);
            return t * t * (3f - 2f * t);
        }

        private float clamp(float v, float lo, float hi) {
            return Math.max(lo, Math.min(hi, v));
        }
    }
}
