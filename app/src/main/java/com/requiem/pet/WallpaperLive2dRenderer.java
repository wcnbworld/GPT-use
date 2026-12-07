package com.requiem.pet;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.*;
import android.os.BatteryManager;
import android.os.SystemClock;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Native Android Canvas Live2D-style character renderer for PetWallpaperService.
 * Independent from the large sprite sheet mode; uses 19 tightly cropped WebP parts,
 * 16-segment continuous 2-bone skinned puff sleeves, 14-strip skirt sway, global gaze,
 * straight-line natural blink / sleep eyes, and real-time SpeechMouthLevel lip-sync.
 */
final class WallpaperLive2dRenderer {
    private static final float REF_W = 384f;
    private static final float REF_H = 432f;
    private static final float DEG = (float) (Math.PI / 180.0);

    // Exact 384x432 skeleton rest coordinates
    private static final float ROOT_X = 192f, ROOT_Y = 224f;
    private static final float SPINE_X = 192f, SPINE_Y = 198f;
    private static final float CHEST_X = 192f, CHEST_Y = 168f;
    private static final float NECK_X = 192f, NECK_Y = 152f;
    private static final float HEAD_X = 192f, HEAD_Y = 108f;
    private static final float SH_L_X = 158f, SH_L_Y = 176f;
    private static final float EL_L_X = 132f, EL_L_Y = 214f;
    private static final float WR_L_X = 118f, WR_L_Y = 246f;
    private static final float SH_R_X = 226f, SH_R_Y = 176f;
    private static final float EL_R_X = 252f, EL_R_Y = 214f;
    private static final float WR_R_X = 266f, WR_R_Y = 246f;
    private static final float HIP_L_X = 174f, HIP_L_Y = 242f;
    private static final float ANK_L_X = 168f, ANK_L_Y = 360f;
    private static final float HIP_R_X = 210f, HIP_R_Y = 242f;
    private static final float ANK_R_X = 216f, ANK_R_Y = 360f;

    private static final class SpritePart {
        final Bitmap bmp;
        final float x, y, w, h;
        SpritePart(Bitmap bmp, float x, float y, float w, float h) {
            this.bmp = bmp; this.x = x; this.y = y; this.w = w; this.h = h;
        }
        boolean ready() { return bmp != null && !bmp.isRecycled(); }
    }

    private static final class Particle {
        float x, y, vx, vy, life;
        String text;
        int color;
        boolean active;
    }

    private final Context context;
    private final Random random = new Random();
    private final Map<String, SpritePart> parts = new HashMap<>();
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final RectF petBounds = new RectF();
    private final Path clipPath = new Path();
    private final Path spinePath = new Path();
    private final Matrix triMatrix = new Matrix();
    private final float[] srcTri = new float[6];
    private final float[] dstTri = new float[6];
    private final float[][] sleeveRPts = new float[17][4];
    private final float[][] sleeveDPts = new float[17][4];
    private final Particle[] particles = new Particle[20];
    private final LinearGradient scleraGradL;
    private final LinearGradient scleraGradR;
    private final LinearGradient lidShadowGradL;
    private final LinearGradient lidShadowGradR;

    // Layout & viewport
    private int scalePercent = 100;
    private int posXPercent = 50;
    private int posYPercent = 54;
    private float viewScale = 1f, viewOx = 0f, viewOy = 0f;

    // Timing & state machine
    private boolean ready;
    private long lastTickMs;
    private long hiddenAtMs;
    private float animTime;
    private String activeAction = "idle";
    private long actionUntilMs;
    private long nextAutoMs;
    private long lastBatteryCheckMs;
    private boolean lowBattery;

    // Multi-tap combo tracking (head / body / foot)
    private int headTapCount, bodyTapCount, footTapCount;
    private long headTapWindowMs, bodyTapWindowMs, footTapWindowMs;
    private float patEnergy;

    // Gaze & blink
    private float targetGazeX, targetGazeY;
    private float smoothLookX, smoothLookY;
    private long gazeUntilMs;
    private float blinkTimer = 2.8f;
    private float blinkVal;

    // Smoothed pose parameters
    private float smRootX, smRootY, smBodyZ, smHeadX, smHeadY, smHeadZ;
    private float smArmL, smForearmL, smArmScaleL = 1f;
    private float smArmR, smForearmR, smArmScaleR = 1f;
    private float smFootLiftL, smFootLiftR, smFootSlideL, smFootSlideR;
    private float smHeadSquish, smBodySquish;

    // Pendulum skirt physics
    private float prevRootX = ROOT_X, prevBodyZ;
    private float physSkirtLAng, physSkirtLVel;
    private float physSkirtRAng, physSkirtRVel;
    private float physApronAng, physApronVel;

    // Computed joint world positions (384x432 space)
    private float pRootX, pRootY, pSpineX, pSpineY, pChestX, pChestY, pNeckX, pNeckY, pHeadX, pHeadY;
    private float pShLX, pShLY, pElLX, pElLY, pWrLX, pWrLY;
    private float pShRX, pShRY, pElRX, pElRY, pWrRX, pWrRY;
    private float pAnkLX, pAnkLY, pAnkRX, pAnkRY;
    private float rotSpine, rotHead, rotArmL, rotForearmL, rotArmR, rotForearmR;
    private float totalHeadX, totalHeadY;
    private String autoExpr;
    private float blushBoost;
    private String mouthMode = "none";

    WallpaperLive2dRenderer(Context context) {
        this.context = context.getApplicationContext();
        for (int i = 0; i < particles.length; i++) particles[i] = new Particle();
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        float eyeLx = 168.0f - HEAD_X, eyeRx = 213.5f - HEAD_X, eyeY = 115.0f - HEAD_Y;
        int[] scleraColors = new int[]{0xFFC8C4CF, 0xFFEBE8EE, 0xFFFAF8FA, 0xFFF4EFF2};
        float[] scleraStops = new float[]{0f, 0.28f, 0.65f, 1f};
        scleraGradL = new LinearGradient(eyeLx, eyeY - 9.5f, eyeLx, eyeY + 9.5f, scleraColors, scleraStops, Shader.TileMode.CLAMP);
        scleraGradR = new LinearGradient(eyeRx, eyeY - 9.5f, eyeRx, eyeY + 9.5f, scleraColors, scleraStops, Shader.TileMode.CLAMP);
        lidShadowGradL = new LinearGradient(eyeLx, eyeY - 9.5f, eyeLx, eyeY - 2.0f, 0x5C2A1826, 0x002A1826, Shader.TileMode.CLAMP);
        lidShadowGradR = new LinearGradient(eyeRx, eyeY - 9.5f, eyeRx, eyeY - 2.0f, 0x5C2A1826, 0x002A1826, Shader.TileMode.CLAMP);
        loadAssets();
    }

    private void loadAssets() {
        AssetManager assets = context.getAssets();
        try {
            String jsonText;
            try (InputStream in = assets.open("live2d-pet/meta.json")) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                jsonText = new String(bos.toByteArray(), StandardCharsets.UTF_8);
            }
            JSONObject meta = new JSONObject(jsonText);
            java.util.Iterator<String> keys = meta.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONObject item = meta.optJSONObject(k);
                if (item == null) continue;
                String file = item.optString("file");
                Bitmap bmp;
                try (InputStream is = assets.open("live2d-pet/" + file)) {
                    bmp = BitmapFactory.decodeStream(is);
                }
                if (bmp != null) {
                    parts.put(k, new SpritePart(bmp,
                            (float) item.optDouble("x"),
                            (float) item.optDouble("y"),
                            (float) item.optDouble("w"),
                            (float) item.optDouble("h")));
                }
            }
            ready = parts.containsKey("head_base") && parts.containsKey("body_dress")
                    && parts.containsKey("sleeveL") && parts.containsKey("sleeveR");
        } catch (Exception | OutOfMemoryError ignored) {
            release();
        }
    }

    boolean ready() { return ready; }
    String currentAction() { return activeAction; }

    void setLayout(int xPercent, int yPercent, int sizePercent) {
        this.posXPercent = WallpaperLayout.percent(xPercent);
        this.posYPercent = WallpaperLayout.percent(yPercent);
        this.scalePercent = WallpaperLayout.size(sizePercent);
    }

    void onVisible(long nowMs, boolean replying) {
        lastTickMs = nowMs;
        if (!replying && hiddenAtMs > 0 && (nowMs - hiddenAtMs) >= 180_000L) {
            // Away >= 3 minutes: welcome back greeting!
            triggerAction(random.nextInt(100) < 80 ? "wave" : "bow", nowMs, 3400L);
        }
        hiddenAtMs = 0L;
        if (nextAutoMs <= nowMs) nextAutoMs = nowMs + 14_000L;
    }

    void onHidden(long nowMs) {
        hiddenAtMs = nowMs;
        gazeUntilMs = 0L;
        targetGazeX = targetGazeY = 0f;
        lastTickMs = 0L;
    }

    void gaze(float screenX, float screenY, long nowMs) {
        if (petBounds.width() <= 1f || petBounds.height() <= 1f) return;
        float eyeWorldY = petBounds.top + petBounds.height() * (115f / REF_H);
        targetGazeX = clamp((screenX - petBounds.centerX()) / Math.max(160f, petBounds.width() * 0.95f), -1f, 1f);
        targetGazeY = clamp((screenY - eyeWorldY) / Math.max(180f, petBounds.height() * 0.85f), -0.85f, 0.85f);
        gazeUntilMs = nowMs + 1600L;
    }

    boolean headHit(float x, float y) {
        return petBounds.contains(x, y) && y < petBounds.top + petBounds.height() * 0.42f;
    }

    boolean bodyHit(float x, float y) {
        if (!petBounds.contains(x, y)) return false;
        float top = petBounds.top + petBounds.height() * 0.42f;
        float bot = petBounds.top + petBounds.height() * 0.78f;
        return y >= top && y < bot;
    }

    boolean footHit(float x, float y) {
        return petBounds.contains(x, y) && y >= petBounds.top + petBounds.height() * 0.78f;
    }

    void onHeadTap(long nowMs, boolean replying) {
        if (replying) return;
        if (nowMs - headTapWindowMs > 3000L) headTapCount = 0;
        headTapWindowMs = nowMs;
        headTapCount++;
        patEnergy = Math.min(1f, patEnergy + 0.55f);
        if (headTapCount >= 3) {
            headTapCount = 0;
            triggerAction(random.nextInt(100) < 70 ? "shy" : "cheer", nowMs, 4200L);
            spawnParticle(192f, 68f, "♥", 0xFFF472B6);
        } else {
            triggerAction("pat", nowMs, 2600L);
            spawnParticle(192f, 66f, random.nextBoolean() ? "♥" : "✦", 0xFFF472B6);
        }
    }

    void onBodyTap(long nowMs, boolean replying) {
        if (replying) return;
        if ("sleep".equals(activeAction)) {
            bodyTapCount = 0;
            triggerAction("startle", nowMs, 2200L);
            spawnParticle(232f, 52f, "!", 0xFFF59E0B);
            return;
        }
        if (nowMs - bodyTapWindowMs > 3000L) bodyTapCount = 0;
        bodyTapWindowMs = nowMs;
        bodyTapCount++;
        if (bodyTapCount >= 3) {
            bodyTapCount = 0;
            triggerAction(random.nextInt(100) < 65 ? "pout" : "startle", nowMs, 3200L);
        } else {
            triggerAction("eat", nowMs, 4800L);
        }
    }

    void onFootTap(long nowMs, boolean replying) {
        if (replying) return;
        if (nowMs - footTapWindowMs > 2800L) footTapCount = 0;
        footTapWindowMs = nowMs;
        footTapCount++;
        if (footTapCount >= 3) {
            footTapCount = 0;
            triggerAction("startle", nowMs, 2200L);
        } else {
            triggerAction("jump", nowMs, 2400L);
        }
    }

    private void triggerAction(String action, long nowMs, long durationMs) {
        activeAction = action;
        actionUntilMs = nowMs + durationMs;
    }

    long recommendedDelayMs(boolean reduceMotion, boolean replying) {
        if (reduceMotion) return 66L;
        if (replying || !"idle".equals(activeAction)) return 16L;
        return 32L;
    }

    void draw(Canvas canvas, int surfaceW, int surfaceH, PetRepository repo, boolean replying, String autonomyPreset) {
        if (!ready || surfaceW <= 0 || surfaceH <= 0) return;
        long nowMs = SystemClock.uptimeMillis();
        float dt = lastTickMs == 0L ? 0.016f : Math.min(0.05f, Math.max(0.004f, (nowMs - lastTickMs) / 1000f));
        lastTickMs = nowMs;

        boolean reduceMotion = repo.reduceMotion();
        boolean allowEye = repo.eyeTracking() && !reduceMotion;
        boolean allowBlink = repo.naturalBlink() && !reduceMotion;
        boolean allowOverlay = repo.expressionOverlay();
        boolean allowLipSync = repo.audioLipSync();

        // 1. Update bounds matching WallpaperIdleView scale & position
        float petW = Math.min(surfaceW * 0.72f, surfaceH * 0.42f * (REF_W / REF_H)) * scalePercent / 100f;
        float petH = petW * (REF_H / REF_W);
        float left = WallpaperLayout.position(surfaceW, posXPercent) - petW * 0.5f;
        float top = WallpaperLayout.position(surfaceH, posYPercent) - petH * 0.5f;
        petBounds.set(left, top, left + petW, top + petH);
        viewScale = petW / REF_W;
        viewOx = left;
        viewOy = top;

        // 2. Update triggers & autonomous state machine
        updateTriggers(nowMs, replying, autonomyPreset, reduceMotion);

        // 3. Advance clock, gaze, blink, particles
        animTime += reduceMotion ? dt * 0.35f : dt;
        if (!allowEye || nowMs >= gazeUntilMs) {
            targetGazeX = 0f;
            targetGazeY = 0f;
        }
        float kLook = Math.min(1f, dt * 14f);
        smoothLookX += (targetGazeX - smoothLookX) * kLook;
        smoothLookY += (targetGazeY - smoothLookY) * kLook;
        patEnergy = Math.max(0f, patEnergy - dt * 0.55f);

        if (allowBlink) {
            blinkTimer -= dt;
            if (blinkTimer <= 0f) {
                blinkVal = Math.min(1f, blinkVal + dt * 15f);
                if (blinkVal >= 1f) blinkTimer = 2.6f + random.nextFloat() * 2.5f;
            } else if (blinkVal > 0f) {
                blinkVal = Math.max(0f, blinkVal - dt * 10f);
            }
        } else {
            blinkVal = 0f;
        }

        // 4. Compute pose & physics
        float liveVoiceLevel = (replying && allowLipSync && SpeechMouthLevel.isFresh(nowMs))
                ? SpeechMouthLevel.level(nowMs) : -1f;
        computePose(animTime, dt, allowOverlay, liveVoiceLevel, reduceMotion);

        // 5. Render in exact 384x432 Live2D space
        int save = canvas.save();
        canvas.translate(viewOx, viewOy);
        canvas.scale(viewScale, viewScale);

        // Ground shadow
        float groundLift = Math.min(smFootLiftL, smFootLiftR);
        float liftFactor = Math.max(0.45f, 1f - groundLift / 95f);
        shapePaint.setShader(null);
        shapePaint.setStyle(Paint.Style.FILL);
        shapePaint.setColor(Color.argb((int) (58 * liftFactor), 20, 30, 40));
        dstRect.set(pRootX - 68f * liftFactor, 414f - 10f * liftFactor,
                pRootX + 68f * liftFactor, 414f + 10f * liftFactor);
        canvas.drawOval(dstRect, shapePaint);

        boolean armRBehindHead = "think".equals(activeAction);
        boolean isStretch = "stretch".equals(activeAction);
        boolean isWave = "wave".equals(activeAction);
        boolean isShy = "shy".equals(activeAction);
        boolean isEat = "eat".equals(activeAction);

        boolean waveReady = isWave && smForearmL > 45f;
        boolean shyLReady = isShy && smForearmL > 78f;
        boolean shyRReady = isShy && smForearmR < -78f;
        boolean eatReady = isEat && smForearmR < -78f;
        boolean armLFront = !isStretch && (waveReady || shyLReady);
        boolean armRFront = !armRBehindHead && !isStretch && (shyRReady || eatReady);
        String varL = waveReady ? "wave" : (shyLReady ? "shy" : "");
        String varR = shyRReady ? "shy" : (eatReady ? "eat" : "");

        // 1. Legs + Boots
        renderLeg(canvas, true);
        renderLeg(canvas, false);

        // 2a. Torso-locked shoulder-socket puff caps (seals shoulder gap at all arm angles)
        renderShoulderCaps(canvas);

        // 2b. Skinned puff sleeves + back hands
        drawSkinnedSleeve(canvas, parts.get("sleeveL"), SH_L_X, SH_L_Y, EL_L_X, EL_L_Y,
                pShLX, pShLY, pElLX, pElLY, pWrLX, pWrLY, smArmScaleL);
        drawSkinnedSleeve(canvas, parts.get("sleeveR"), SH_R_X, SH_R_Y, EL_R_X, EL_R_Y,
                pShRX, pShRY, pElRX, pElRY, pWrRX, pWrRY, smArmScaleR);
        if (!armLFront) renderForearm(canvas, true, varL);
        if (!armRFront) renderForearm(canvas, false, varR);

        // 3. Body + Green Vest + Apron + 14-strip Skirt Sway
        renderBodyDress(canvas);

        // 4. Head + Hair + Moving Irises + Straight-Line Sleep/Blink + Lip-Sync Mouth
        renderHeadAndFace(canvas, allowOverlay);

        // 5. Front hands (wave / shy / eat cookie)
        if (armLFront) renderForearm(canvas, true, varL);
        if (armRFront) renderForearm(canvas, false, varR);

        // 6. Floating particles
        if (allowOverlay) renderParticles(canvas, dt);

        canvas.restoreToCount(save);
    }

    private void updateTriggers(long nowMs, boolean replying, String autonomyPreset, boolean reduceMotion) {
        if (replying) {
            if (!"talk".equals(activeAction)) activeAction = "talk";
            actionUntilMs = nowMs + 600L;
            return;
        }
        if ("talk".equals(activeAction)) {
            activeAction = "idle";
            nextAutoMs = nowMs + autoIntervalMs(autonomyPreset);
            return;
        }
        if (!"idle".equals(activeAction)) {
            if (nowMs >= actionUntilMs) {
                activeAction = "idle";
                nextAutoMs = nowMs + autoIntervalMs(autonomyPreset);
            }
            return;
        }
        if (reduceMotion) return;
        if (nextAutoMs == 0L) {
            nextAutoMs = nowMs + autoIntervalMs(autonomyPreset);
            return;
        }
        if (nowMs < nextAutoMs) return;

        nextAutoMs = nowMs + autoIntervalMs(autonomyPreset);
        int idleChance = "quiet".equals(autonomyPreset) ? 75 : ("lively".equals(autonomyPreset) ? 34 : 50);
        if (random.nextInt(100) < idleChance) return;

        // Check battery at most once per minute
        if (nowMs - lastBatteryCheckMs > 60_000L) {
            lastBatteryCheckMs = nowMs;
            try {
                BatteryManager bm = context.getSystemService(BatteryManager.class);
                if (bm != null) {
                    int pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                    lowBattery = pct > 0 && pct <= 20 && !bm.isCharging();
                }
            } catch (RuntimeException ignored) {}
        }

        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        boolean lateNight = (hour >= 23 || hour < 7);
        boolean drowsyTime = (hour >= 13 && hour < 15) || hour == 22;

        if (lateNight || lowBattery) {
            int r = random.nextInt(100);
            if (r < 58) triggerAction("sleep", nowMs, 12_000L + random.nextInt(6000));
            else if (r < 85) triggerAction("tired", nowMs, 6000L + random.nextInt(3000));
            else triggerAction("stretch", nowMs, 3800L);
            return;
        }
        if (drowsyTime) {
            int r = random.nextInt(100);
            if (r < 28) triggerAction("sleep", nowMs, 9000L + random.nextInt(4000));
            else if (r < 48) triggerAction("stretch", nowMs, 3800L);
            else if (r < 64) triggerAction("tired", nowMs, 5200L);
            else if (r < 82) triggerAction("lookaround", nowMs, 4200L);
            else triggerAction("eat", nowMs, 4600L);
            return;
        }
        // Daytime lively rotation
        int r = random.nextInt(100);
        if (r < 24) triggerAction("lookaround", nowMs, 4400L);
        else if (r < 42) triggerAction("eat", nowMs, 4600L);
        else if (r < 56) triggerAction("sway", nowMs, 4200L);
        else if (r < 68) triggerAction("stretch", nowMs, 3800L);
        else if (r < 79) triggerAction("think", nowMs, 4000L);
        else if (r < 88 && !"quiet".equals(autonomyPreset)) triggerAction("walk", nowMs, 4200L);
        else if (r < 95) triggerAction("wave", nowMs, 3400L);
        else triggerAction("jump", nowMs, 2400L);
    }

    private static long autoIntervalMs(String preset) {
        if ("quiet".equals(preset)) return 30_000L;
        if ("lively".equals(preset)) return 12_000L;
        return 20_000L;
    }

    private void computePose(float at, float dt, boolean allowOverlay, float liveVoiceLevel, boolean reduceMotion) {
        float tgRootX = 0, tgRootY = 0, tgBodyZ = 0;
        float tgHeadX = 0, tgHeadY = 0, tgHeadZ = 0;
        float tgArmL = 0, tgForearmL = 0, tgArmScaleL = 1f;
        float tgArmR = 0, tgForearmR = 0, tgArmScaleR = 1f;
        float tgFootLiftL = 0, tgFootLiftR = 0, tgFootSlideL = 0, tgFootSlideR = 0;
        float tgHeadSquish = 0, tgBodySquish = 0;
        float breath = (float) (Math.sin(at * 2.15) * 0.85 + Math.sin(at * 4.3) * 0.15);

        autoExpr = null;
        blushBoost = 0f;
        mouthMode = "none";

        switch (activeAction) {
            case "idle":
                tgRootY = -breath * 1.9f;
                tgRootX = (float) Math.sin(at * 0.85) * 2.0f;
                tgBodyZ = (float) Math.sin(at * 0.85) * 2.0f;
                tgHeadZ = (float) Math.sin(at * 0.85 - 0.5) * 3.8f;
                tgHeadY = -breath * 1.5f;
                tgArmL = breath * 2.5f;
                tgArmR = -breath * 2.5f;
                break;
            case "pat": {
                float p = (float) Math.sin(at * 5.2) * 0.5f + 0.5f;
                tgHeadSquish = 0.055f + p * 0.05f;
                tgHeadY = 7f + p * 6f;
                tgHeadZ = (float) Math.sin(at * 2.6) * 8.5f;
                tgBodySquish = 0.025f + p * 0.02f;
                tgRootY = 2.5f + p * 2.5f;
                tgArmL = 14f + p * 8f;
                tgArmR = -14f - p * 8f;
                autoExpr = "happy";
                blushBoost = 0.5f;
                break;
            }
            case "talk": {
                float mLevel;
                float phrase = 0.5f + 0.5f * (float) Math.sin(at * 2.1);
                float pauseGate = Math.sin(at * 1.45) > -0.58 ? 1f : 0f;
                if (liveVoiceLevel >= 0f) {
                    mLevel = liveVoiceLevel;
                } else {
                    float syl = (float) (Math.sin(at * 13.8) * 0.52 + Math.sin(at * 21.5 + 1.1) * 0.28 + Math.sin(at * 6.8) * 0.24);
                    mLevel = pauseGate > 0f ? clamp((syl + 0.62f) * 0.64f * (0.55f + 0.45f * phrase), 0f, 1f) : 0f;
                }
                mouthMode = mLevel >= 0.52f ? "talk_open" : (mLevel >= 0.16f ? "talk_half" : "none");
                tgRootY = -breath * 1.4f + (float) Math.sin(at * 2.4) * 1.2f;
                tgRootX = (float) Math.sin(at * 1.2) * 2.0f;
                tgBodyZ = (float) Math.sin(at * 1.6) * 2.2f;
                tgHeadZ = (float) (Math.sin(at * 2.2 + 0.5) * 4.5 + Math.sin(at * 5.0) * 1.4);
                tgHeadX = (float) Math.sin(at * 1.3) * 3.2f;
                tgHeadY = -(float) Math.abs(Math.sin(at * 4.4)) * 2.2f * (mLevel > 0.1f ? 1f : 0.3f);
                tgArmL = 12f + (float) Math.sin(at * 2.1 + 0.4) * 7f;
                tgForearmL = 14f + (float) Math.sin(at * 2.7 + 0.8) * 10f;
                tgArmR = -(16f + (float) Math.sin(at * 2.4) * 10f * (0.5f + 0.5f * pauseGate));
                tgForearmR = -(20f + (float) Math.sin(at * 3.8 + 0.6) * 16f * pauseGate);
                break;
            }
            case "wave":
                tgRootY = -breath * 1.6f;
                tgBodyZ = -4.0f + (float) Math.sin(at * 3.4) * 2.0f;
                tgHeadZ = -6.0f + (float) Math.sin(at * 3.4 + 0.5) * 3.0f;
                tgArmL = 42f + (float) Math.sin(at * 6.8) * 6f;
                tgForearmL = 82f + (float) Math.sin(at * 6.8) * 16f;
                tgArmR = -5f + (float) Math.sin(at * 2.2) * 3.5f;
                tgForearmR = -5f;
                autoExpr = "happy";
                break;
            case "sway": {
                float s = (float) Math.sin(at * 3.2);
                tgRootX = s * 10f;
                tgRootY = -(float) Math.abs(s) * 4f - breath * 1.2f;
                tgBodyZ = s * 8.5f;
                tgHeadZ = (float) Math.sin(at * 3.2 - 0.45) * 11f;
                tgArmL = 18f + s * 22f;
                tgForearmL = 12f + s * 16f;
                tgArmR = -18f + s * 22f;
                tgForearmR = -12f + s * 16f;
                autoExpr = "happy";
                break;
            }
            case "walk": {
                float w = at * 5.0f;
                float stepL = Math.max(0f, (float) Math.sin(w));
                float stepR = Math.max(0f, (float) Math.sin(w + Math.PI));
                tgFootLiftL = stepL * 15f;
                tgFootLiftR = stepR * 15f;
                tgRootY = -(float) Math.abs(Math.sin(w)) * 5.5f + 1.5f;
                tgRootX = (float) Math.sin(w) * 3.2f;
                tgBodyZ = (float) Math.sin(w) * 3.4f;
                tgHeadZ = (float) Math.sin(w - 0.35) * 4.0f;
                tgArmL = (float) Math.sin(w + Math.PI) * 24f + 5f;
                tgForearmL = Math.max(0f, (float) Math.sin(w + Math.PI)) * 18f + 5f;
                tgArmR = (float) Math.sin(w) * 24f - 5f;
                tgForearmR = -Math.max(0f, (float) Math.sin(w)) * 18f - 5f;
                break;
            }
            case "jump": {
                float p = (at * 0.92f) % 1.0f;
                if (p < 0.22f) {
                    float k = (float) Math.sin((p / 0.22f) * Math.PI * 0.5f);
                    tgRootY = k * 14f; tgBodySquish = k * 0.09f; tgHeadSquish = k * 0.05f;
                    tgArmL = -14f * k; tgArmR = 14f * k; tgHeadY = 7f * k;
                } else if (p < 0.72f) {
                    float u = (p - 0.22f) / 0.50f;
                    float arc = (float) Math.sin(u * Math.PI);
                    tgRootY = -arc * 30f; tgFootLiftL = arc * 34f; tgFootLiftR = arc * 34f;
                    tgBodySquish = -arc * 0.04f;
                    tgArmL = 104f * arc; tgForearmL = 16f * arc;
                    tgArmR = -104f * arc; tgForearmR = -16f * arc;
                    tgHeadZ = (float) Math.sin(u * Math.PI * 2) * 4.5f;
                    autoExpr = "happy";
                } else {
                    float u = (p - 0.72f) / 0.28f;
                    float land = (float) Math.sin(u * Math.PI);
                    tgRootY = land * 10f; tgBodySquish = land * 0.07f; tgHeadSquish = land * 0.04f;
                }
                break;
            }
            case "sleep": {
                float p = (at * 0.38f) % 1.0f;
                autoExpr = (p > 0.38f && p < 0.82f) ? "sleepy" : "tired";
                if (p < 0.78f) {
                    float droop = p / 0.78f;
                    tgHeadY = 5f + droop * 15f;
                    tgHeadZ = 5f + droop * 11f;
                    tgBodyZ = 2f + droop * 3.5f;
                    tgRootY = 3f + droop * 3.5f - breath * 1.4f;
                    tgArmL = -5f; tgArmR = 5f;
                    if (allowOverlay && droop > 0.45f && random.nextFloat() < dt * 1.3f) {
                        spawnParticle(238f + (random.nextFloat() - 0.5f) * 18f, 44f,
                                random.nextBoolean() ? "Z" : "z", 0xFF93C5FD);
                    }
                } else {
                    float jerk = (float) Math.sin(((p - 0.78f) / 0.22f) * Math.PI);
                    tgHeadY = -jerk * 8f; tgHeadZ = -jerk * 3f;
                    tgRootY = -jerk * 5f; tgArmL = jerk * 18f; tgArmR = -jerk * 18f;
                }
                break;
            }
            case "tired": {
                float sigh = (float) Math.sin(at * 1.25) * 0.5f + 0.5f;
                autoExpr = "tired";
                mouthMode = sigh > 0.55f ? "sigh" : "none";
                tgRootY = 6f + sigh * 6.5f;
                tgBodySquish = 0.04f + sigh * 0.04f;
                tgBodyZ = -2.5f + (float) Math.sin(at * 0.65) * 2.5f;
                tgHeadZ = 8f + sigh * 4.5f;
                tgHeadY = 12f + sigh * 7f;
                tgArmL = -10f - sigh * 4f; tgForearmL = 4f;
                tgArmR = 10f + sigh * 4f; tgForearmR = -4f;
                if (allowOverlay && sigh > 0.72f && random.nextFloat() < dt * 1.1f) {
                    spawnParticle(234f + (random.nextFloat() - 0.5f) * 14f, 62f, "💧", 0xFF7DD3FC);
                }
                break;
            }
            case "startle": {
                float p = (at * 0.55f) % 1.0f;
                mouthMode = p < 0.45f ? "open" : "none";
                if (p < 0.16f) {
                    float hop = (float) Math.sin((p / 0.16f) * Math.PI);
                    tgRootY = -hop * 20f; tgFootLiftL = hop * 16f; tgFootLiftR = hop * 16f;
                    tgArmL = 56f * hop + 16f; tgForearmL = 34f * hop + 10f;
                    tgArmR = -56f * hop - 16f; tgForearmR = -34f * hop - 10f;
                    tgHeadY = -hop * 8f;
                } else if (p < 0.58f) {
                    float sh = (float) Math.sin(at * 34) * (1f - (p - 0.16f) / 0.42f);
                    tgRootX = sh * 4.5f; tgHeadZ = sh * 5f;
                    tgArmL = 30f + sh * 8f; tgForearmL = 18f;
                    tgArmR = -30f - sh * 8f; tgForearmR = -18f;
                } else {
                    tgRootY = -breath * 1.5f;
                }
                break;
            }
            case "think":
                tgHeadZ = 15f + (float) Math.sin(at * 1.4) * 2.5f;
                tgBodyZ = 3.5f;
                tgRootY = -breath * 1.3f;
                tgArmR = -32f; tgForearmR = -112f;
                tgArmL = -4f + breath * 1.5f; tgForearmL = 6f;
                if (allowOverlay && random.nextFloat() < dt * 0.9f) {
                    spawnParticle(236f, 44f, "?", 0xFFFDE047);
                }
                break;
            case "stretch": {
                float p = (at * 0.42f) % 1.0f;
                float st = (float) Math.sin(Math.min(1f, p * 1.25f) * Math.PI);
                tgRootY = -st * 12f;
                tgBodySquish = -st * 0.06f;
                tgHeadY = -st * 5f;
                tgHeadZ = (float) Math.sin(at * 2.6) * 5f * st;
                tgArmL = st * 118f; tgForearmL = st * 18f;
                tgArmR = -st * 118f; tgForearmR = -st * 18f;
                autoExpr = st > 0.4f ? "happy" : null;
                break;
            }
            case "shy": {
                float w = (float) Math.sin(at * 4.2);
                tgRootX = w * 5f; tgBodyZ = w * 4.2f;
                tgHeadZ = -w * 8.5f; tgHeadY = 4f;
                tgArmL = 16f + w * 2.5f; tgForearmL = 152f + w * 4f;
                tgArmR = -16f + w * 2.5f; tgForearmR = -152f + w * 4f;
                autoExpr = "happy"; blushBoost = 0.72f;
                if (allowOverlay && random.nextFloat() < dt * 1.6f) {
                    spawnParticle(192f + (random.nextFloat() - 0.5f) * 60f, 52f, "♥", 0xFFF472B6);
                }
                break;
            }
            case "pout": {
                float s = at * 7.8f;
                float stompL = Math.max(0f, (float) Math.sin(s));
                float stompR = Math.max(0f, (float) Math.sin(s + Math.PI));
                tgFootLiftL = stompL * 15f; tgFootLiftR = stompR * 15f;
                tgRootY = (stompL > 0.1f || stompR > 0.1f) ? -3f : 4f;
                tgBodyZ = (float) Math.sin(s) * 5.5f;
                tgHeadZ = -(float) Math.sin(s) * 9.5f;
                tgArmL = 18f + (float) Math.sin(s) * 14f; tgForearmL = 32f;
                tgArmR = -18f - (float) Math.sin(s) * 14f; tgForearmR = -32f;
                blushBoost = 0.45f;
                break;
            }
            case "cheer": {
                float b = at * 7.4f;
                float hop = (float) Math.abs(Math.sin(b));
                tgRootY = -hop * 16f;
                tgFootLiftL = Math.max(0f, (float) Math.sin(b)) * 18f;
                tgFootLiftR = Math.max(0f, (float) Math.sin(b + Math.PI)) * 18f;
                tgBodyZ = (float) Math.sin(b * 0.5f) * 7.5f;
                tgHeadZ = (float) Math.sin(b * 0.5f + 0.5f) * 9f;
                tgArmL = 94f + (float) Math.sin(b) * 14f; tgForearmL = 16f + (float) Math.sin(b) * 10f;
                tgArmR = -94f + (float) Math.sin(b + Math.PI) * 14f; tgForearmR = -16f - (float) Math.sin(b + Math.PI) * 10f;
                autoExpr = "happy";
                if (allowOverlay && random.nextFloat() < dt * 2.2f) {
                    spawnParticle(192f + (random.nextFloat() - 0.5f) * 84f, 42f,
                            random.nextBoolean() ? "♪" : "♫", 0xFF38BDF8);
                }
                break;
            }
            case "eat": {
                float chew = (float) Math.abs(Math.sin(at * 8.2));
                float feed = (float) Math.sin(at * 2.2) * 0.5f + 0.5f;
                mouthMode = chew > 0.35f ? "chew" : "none";
                tgRootY = -chew * 1.8f - breath * 1.1f;
                tgHeadY = 5f + chew * 2.5f;
                tgHeadZ = (float) Math.sin(at * 2.2) * 3.5f;
                tgArmR = -14f - feed * 3f; tgForearmR = -162f - feed * 5f;
                tgArmL = -14f + (float) Math.sin(at * 2.2) * 3f; tgForearmL = 6f;
                autoExpr = "happy"; blushBoost = 0.25f;
                break;
            }
            case "lookaround": {
                float scan = (float) Math.sin(at * 1.45);
                tgHeadX = scan * 6.0f;
                tgHeadZ = scan * 6.5f;
                tgBodyZ = scan * 3.0f;
                tgRootY = -breath * 1.5f;
                tgArmL = 8f + (float) Math.sin(at * 1.45 + 0.6) * 10f;
                tgForearmL = 14f + (float) Math.sin(at * 1.45 + 0.9) * 12f;
                tgArmR = -8f + (float) Math.sin(at * 1.45 - 0.6) * 10f;
                tgForearmR = -14f + (float) Math.sin(at * 1.45 - 0.9) * 12f;
                break;
            }
            case "bow": {
                float p = (at * 0.45f) % 1.0f;
                float dip = p < 0.5f ? (float) Math.sin((p / 0.5f) * Math.PI * 0.5f)
                        : (float) Math.cos(((p - 0.5f) / 0.5f) * Math.PI * 0.5f);
                tgRootY = dip * 11f;
                tgBodySquish = dip * 0.08f;
                tgHeadY = dip * 18f;
                tgHeadSquish = dip * 0.04f;
                tgArmL = -dip * 14f; tgArmR = dip * 14f;
                autoExpr = dip > 0.35f ? "happy" : null;
                break;
            }
        }

        // Smooth interpolation
        float alpha = 1f - (float) Math.exp(-dt * (reduceMotion ? 6f : 11f));
        smRootX += (tgRootX - smRootX) * alpha;
        smRootY += (tgRootY - smRootY) * alpha;
        smBodyZ += (tgBodyZ - smBodyZ) * alpha;
        smHeadX += (tgHeadX - smHeadX) * alpha;
        smHeadY += (tgHeadY - smHeadY) * alpha;
        smHeadZ += (tgHeadZ - smHeadZ) * alpha;
        smArmL += (tgArmL - smArmL) * alpha;
        smForearmL += (tgForearmL - smForearmL) * alpha;
        smArmScaleL += (tgArmScaleL - smArmScaleL) * alpha;
        smArmR += (tgArmR - smArmR) * alpha;
        smForearmR += (tgForearmR - smForearmR) * alpha;
        smArmScaleR += (tgArmScaleR - smArmScaleR) * alpha;
        smFootLiftL += (tgFootLiftL - smFootLiftL) * alpha;
        smFootLiftR += (tgFootLiftR - smFootLiftR) * alpha;
        smFootSlideL += (tgFootSlideL - smFootSlideL) * alpha;
        smFootSlideR += (tgFootSlideR - smFootSlideR) * alpha;
        smHeadSquish += (tgHeadSquish - smHeadSquish) * alpha;
        smBodySquish += (tgBodySquish - smBodySquish) * alpha;

        float patBounce = (float) Math.sin(at * 18) * patEnergy * 4f;
        totalHeadX = smHeadX + smoothLookX * 4.5f;
        totalHeadY = smHeadY + smoothLookY * 4.0f + patEnergy * 6f;
        float totalHeadZ = (smHeadZ + smoothLookX * 5.2f + patBounce) * DEG;
        float totalBodyZ = (smBodyZ + smoothLookX * 1.4f) * DEG;
        float totalArmL = smArmL * DEG;
        float totalForearmL = smForearmL * DEG;
        float totalArmR = smArmR * DEG;
        float totalForearmR = smForearmR * DEG;

        // Forward kinematics
        pRootX = ROOT_X + smRootX;
        pRootY = ROOT_Y + smRootY;
        rotSpine = totalBodyZ;

        float bodySy = 1f - smBodySquish;
        pSpineX = pRootX + rotX(SPINE_X - ROOT_X, (SPINE_Y - ROOT_Y) * bodySy, rotSpine);
        pSpineY = pRootY + rotY(SPINE_X - ROOT_X, (SPINE_Y - ROOT_Y) * bodySy, rotSpine);

        pChestX = pSpineX + rotX(CHEST_X - SPINE_X, (CHEST_Y - SPINE_Y) * bodySy, rotSpine);
        pChestY = pSpineY + rotY(CHEST_X - SPINE_X, (CHEST_Y - SPINE_Y) * bodySy, rotSpine);

        pNeckX = pChestX + rotX(NECK_X - CHEST_X, NECK_Y - CHEST_Y, rotSpine);
        pNeckY = pChestY + rotY(NECK_X - CHEST_X, NECK_Y - CHEST_Y, rotSpine);

        rotHead = rotSpine + totalHeadZ;
        pHeadX = pNeckX + rotX(HEAD_X - NECK_X, HEAD_Y - NECK_Y, rotHead) + totalHeadX * 0.45f;
        pHeadY = pNeckY + rotY(HEAD_X - NECK_X, HEAD_Y - NECK_Y, rotHead) + totalHeadY * 0.45f;

        // Left arm
        pShLX = pChestX + rotX(SH_L_X - CHEST_X, SH_L_Y - CHEST_Y, rotSpine);
        pShLY = pChestY + rotY(SH_L_X - CHEST_X, SH_L_Y - CHEST_Y, rotSpine);
        rotArmL = rotSpine + totalArmL;
        pElLX = pShLX + rotX((EL_L_X - SH_L_X) * smArmScaleL, (EL_L_Y - SH_L_Y) * smArmScaleL, rotArmL);
        pElLY = pShLY + rotY((EL_L_X - SH_L_X) * smArmScaleL, (EL_L_Y - SH_L_Y) * smArmScaleL, rotArmL);
        rotForearmL = rotArmL + totalForearmL;
        pWrLX = pElLX + rotX(WR_L_X - EL_L_X, WR_L_Y - EL_L_Y, rotForearmL);
        pWrLY = pElLY + rotY(WR_L_X - EL_L_X, WR_L_Y - EL_L_Y, rotForearmL);

        // Right arm
        pShRX = pChestX + rotX(SH_R_X - CHEST_X, SH_R_Y - CHEST_Y, rotSpine);
        pShRY = pChestY + rotY(SH_R_X - CHEST_X, SH_R_Y - CHEST_Y, rotSpine);
        rotArmR = rotSpine + totalArmR;
        pElRX = pShRX + rotX((EL_R_X - SH_R_X) * smArmScaleR, (EL_R_Y - SH_R_Y) * smArmScaleR, rotArmR);
        pElRY = pShRY + rotY((EL_R_X - SH_R_X) * smArmScaleR, (EL_R_Y - SH_R_Y) * smArmScaleR, rotArmR);
        rotForearmR = rotArmR + totalForearmR;
        pWrRX = pElRX + rotX(WR_R_X - EL_R_X, WR_R_Y - EL_R_Y, rotForearmR);
        pWrRY = pElRY + rotY(WR_R_X - EL_R_X, WR_R_Y - EL_R_Y, rotForearmR);

        // Legs (exact idle boot gap preserved)
        pAnkLX = ANK_L_X + smRootX * 0.28f + smFootSlideL;
        pAnkLY = ANK_L_Y - smFootLiftL;
        pAnkRX = ANK_R_X + smRootX * 0.28f + smFootSlideR;
        pAnkRY = ANK_R_Y - smFootLiftR;

        // Pendulum physics for skirt sway
        float rootVelX = (pRootX - prevRootX) / Math.max(0.008f, dt);
        float bodyVelZ = (rotSpine - prevBodyZ) / Math.max(0.008f, dt);
        prevRootX = pRootX;
        prevBodyZ = rotSpine;

        float drive = -rootVelX * 0.0045f - bodyVelZ * 0.12f;
        physSkirtLVel += (drive - physSkirtLAng * 22f - physSkirtLVel * 4.5f) * dt;
        physSkirtLAng = clamp(physSkirtLAng + physSkirtLVel * dt, -0.45f, 0.45f);
        physSkirtRVel += (drive - physSkirtRAng * 20f - physSkirtRVel * 4.2f) * dt;
        physSkirtRAng = clamp(physSkirtRAng + physSkirtRVel * dt, -0.45f, 0.45f);
        physApronVel += (drive * 1.15f - physApronAng * 26f - physApronVel * 4.8f) * dt;
        physApronAng = clamp(physApronAng + physApronVel * dt, -0.45f, 0.45f);
    }

    private void renderLeg(Canvas canvas, boolean isLeft) {
        SpritePart sp = parts.get(isLeft ? "legL" : "legR");
        if (sp == null || !sp.ready()) return;
        float j0x = isLeft ? ANK_L_X : ANK_R_X;
        float j0y = isLeft ? ANK_L_Y : ANK_R_Y;
        float pNowX = isLeft ? pAnkLX : pAnkRX;
        float pNowY = isLeft ? pAnkLY : pAnkRY;
        float lift = Math.max(0f, j0y - pNowY);
        float swing = (pNowX - j0x) * 0.015f + (isLeft ? 1f : -1f) * Math.min(0.08f, lift * 0.002f);
        drawSpriteAtBone(canvas, sp, j0x, j0y, pNowX, pNowY, swing);
    }

    private void renderShoulderCaps(Canvas canvas) {
        int save = canvas.save();
        canvas.translate(pRootX, pRootY);
        canvas.rotate(rotSpine / DEG);
        canvas.scale(1f + smBodySquish * 0.35f, 1f - smBodySquish);
        drawShoulderCap(canvas, 158f - ROOT_X, 172f - ROOT_Y, 0.20f / DEG);
        drawShoulderCap(canvas, 226f - ROOT_X, 172f - ROOT_Y, -0.20f / DEG);
        canvas.restoreToCount(save);
    }

    private void drawShoulderCap(Canvas canvas, float cx, float cy, float rotDeg) {
        int save = canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotDeg);
        dstRect.set(-11.5f, -11.8f, 11.5f, 11.8f);
        shapePaint.setShader(null);
        shapePaint.setStyle(Paint.Style.FILL);
        shapePaint.setColor(0xFFFAF0E6);
        canvas.drawOval(dstRect, shapePaint);
        strokePaint.setColor(0xFF4A3731);
        strokePaint.setStrokeWidth(1.6f);
        canvas.drawOval(dstRect, strokePaint);
        canvas.restoreToCount(save);
    }

    private void drawSkinnedSleeve(Canvas canvas, SpritePart sp,
                                   float sh0x, float sh0y, float el0x, float el0y,
                                   float shNowX, float shNowY, float elNowX, float elNowY,
                                   float wrNowX, float wrNowY, float uScale) {
        if (sp == null || !sp.ready()) return;
        float dx0 = el0x - sh0x, dy0 = el0y - sh0y;
        float L1 = (float) Math.hypot(dx0, dy0);
        if (L1 < 1e-3f) L1 = 1f;
        float ux0 = dx0 / L1, uy0 = dy0 / L1;
        float nx0 = -uy0, ny0 = ux0;

        float sStart = -18.0f, sEnd = L1 + 17.0f, halfW = 27.0f;
        float u1x = elNowX - shNowX, u1y = elNowY - shNowY;
        float l1Now = (float) Math.hypot(u1x, u1y);
        if (l1Now < 1e-3f) l1Now = 1f;
        u1x /= l1Now; u1y /= l1Now;

        float u2x = wrNowX - elNowX, u2y = wrNowY - elNowY;
        float l2Now = (float) Math.hypot(u2x, u2y);
        if (l2Now < 1e-3f) l2Now = 1f;
        u2x /= l2Now; u2y /= l2Now;

        double ang1 = Math.atan2(u1y, u1x);
        double ang2 = Math.atan2(u2y, u2x);
        double delta = ang2 - ang1;
        while (delta > Math.PI) delta -= Math.PI * 2.0;
        while (delta < -Math.PI) delta += Math.PI * 2.0;
        double bend = Math.abs(delta);
        float bendSign = delta >= 0 ? 1f : -1f;

        float Ax = shNowX + u1x * sStart * uScale, Ay = shNowY + u1y * sStart * uScale;
        float Bx = elNowX, By = elNowY;
        float Cx = elNowX + u2x * 17.0f, Cy = elNowY + u2y * 17.0f;

        int N = 16;
        for (int i = 0; i <= N; i++) {
            float t = i / (float) N;
            float sr = sStart + t * (sEnd - sStart);
            float rx = sh0x + ux0 * sr - sp.x;
            float ry = sh0y + uy0 * sr - sp.y;
            sleeveRPts[i][0] = rx + nx0 * halfW;
            sleeveRPts[i][1] = ry + ny0 * halfW;
            sleeveRPts[i][2] = rx - nx0 * halfW;
            sleeveRPts[i][3] = ry - ny0 * halfW;

            float omt = 1f - t;
            float px = omt * omt * Ax + 2f * omt * t * Bx + t * t * Cx;
            float py = omt * omt * Ay + 2f * omt * t * By + t * t * Cy;

            float u = clamp((t - 0.22f) / 0.76f, 0f, 1f);
            float su = u * u * (3f - 2f * u);
            double ang = ang1 + delta * su;
            float nx = (float) -Math.sin(ang), ny = (float) Math.cos(ang);

            double bell = Math.exp(-Math.pow((t - 0.62) / 0.26, 2.0));
            float inComp = (float) (1.0 - bell * Math.max(0.0, (bend - 0.75) / (Math.PI - 0.75)) * 0.65);
            float wL = halfW * (bendSign > 0 ? inComp : 1f);
            float wR = halfW * (bendSign < 0 ? inComp : 1f);
            sleeveDPts[i][0] = px + nx * wL;
            sleeveDPts[i][1] = py + ny * wL;
            sleeveDPts[i][2] = px - nx * wR;
            sleeveDPts[i][3] = py - ny * wR;
        }

        // Solid cream Bezier spine underlay eliminates diagonal triangle clip hairlines
        spinePath.reset();
        spinePath.moveTo(Ax + u1x * 12f, Ay + u1y * 12f);
        spinePath.quadTo(Bx, By, Cx - u2x * 3f, Cy - u2y * 3f);
        strokePaint.setColor(0xFFFAF0E6);
        strokePaint.setStrokeWidth(17f);
        canvas.drawPath(spinePath, strokePaint);

        for (int i = 0; i < N; i++) {
            float[] r0 = sleeveRPts[i], r1 = sleeveRPts[i + 1];
            float[] d0 = sleeveDPts[i], d1 = sleeveDPts[i + 1];
            drawTexturedTriangle(canvas, sp.bmp, r0[0], r0[1], r0[2], r0[3], r1[2], r1[3], d0[0], d0[1], d0[2], d0[3], d1[2], d1[3]);
            drawTexturedTriangle(canvas, sp.bmp, r0[0], r0[1], r1[2], r1[3], r1[0], r1[1], d0[0], d0[1], d1[2], d1[3], d1[0], d1[1]);
        }
    }

    private void drawTexturedTriangle(Canvas canvas, Bitmap bmp,
                                      float sx0, float sy0, float sx1, float sy1, float sx2, float sy2,
                                      float dx0, float dy0, float dx1, float dy1, float dx2, float dy2) {
        float denom = (sx0 - sx2) * (sy1 - sy2) - (sx1 - sx2) * (sy0 - sy2);
        if (Math.abs(denom) < 1e-4f) return;

        srcTri[0] = sx0; srcTri[1] = sy0; srcTri[2] = sx1; srcTri[3] = sy1; srcTri[4] = sx2; srcTri[5] = sy2;
        dstTri[0] = dx0; dstTri[1] = dy0; dstTri[2] = dx1; dstTri[3] = dy1; dstTri[4] = dx2; dstTri[5] = dy2;
        if (!triMatrix.setPolyToPoly(srcTri, 0, dstTri, 0, 3)) return;

        float cx = (dx0 + dx1 + dx2) / 3f, cy = (dy0 + dy1 + dy2) / 3f;
        float p0x = expandPt(dx0, cx, dx0 - cx, dy0 - cy);
        float p0y = expandPt(dy0, cy, dy0 - cy, dx0 - cx);
        float p1x = expandPt(dx1, cx, dx1 - cx, dy1 - cy);
        float p1y = expandPt(dy1, cy, dy1 - cy, dx1 - cx);
        float p2x = expandPt(dx2, cx, dx2 - cx, dy2 - cy);
        float p2y = expandPt(dy2, cy, dy2 - cy, dx2 - cx);

        int save = canvas.save();
        clipPath.reset();
        clipPath.moveTo(p0x, p0y);
        clipPath.lineTo(p1x, p1y);
        clipPath.lineTo(p2x, p2y);
        clipPath.close();
        canvas.clipPath(clipPath);
        canvas.drawBitmap(bmp, triMatrix, bmpPaint);
        canvas.restoreToCount(save);
    }

    private static float expandPt(float v, float c, float dv, float other) {
        float len = (float) Math.hypot(dv, other);
        return len > 1e-4f ? v + (dv / len) * 1.25f : v;
    }

    private void renderForearm(Canvas canvas, boolean isLeft, String variant) {
        String key = "hand" + (isLeft ? "L_" : "R_") + (variant.isEmpty() ? "idle" : variant);
        SpritePart sp = parts.get(key);
        if (sp == null || !sp.ready()) sp = parts.get(isLeft ? "handL_idle" : "handR_idle");
        if (sp == null || !sp.ready()) return;
        float wr0x = isLeft ? WR_L_X : WR_R_X;
        float wr0y = isLeft ? WR_L_Y : WR_R_Y;
        float wrNowX = isLeft ? pWrLX : pWrRX;
        float wrNowY = isLeft ? pWrLY : pWrRY;
        float ang = isLeft ? rotForearmL : rotForearmR;
        drawSpriteAtBone(canvas, sp, wr0x, wr0y, wrNowX, wrNowY, ang);
    }

    private void renderBodyDress(Canvas canvas) {
        SpritePart sp = parts.get("body_dress");
        if (sp == null || !sp.ready()) return;

        int save = canvas.save();
        canvas.translate(pRootX, pRootY);
        canvas.rotate(rotSpine / DEG);
        canvas.scale(1f + smBodySquish * 0.35f, 1f - smBodySquish);

        float splitY = 232f;
        int topH = Math.min(sp.bmp.getHeight(), Math.max(1, Math.round(splitY - sp.y + 2f)));
        srcRect.set(0, 0, sp.bmp.getWidth(), topH);
        dstRect.set(sp.x - ROOT_X, sp.y - ROOT_Y, sp.x - ROOT_X + sp.w, sp.y - ROOT_Y + topH);
        canvas.drawBitmap(sp.bmp, srcRect, dstRect, bmpPaint);

        float skirtEnd = sp.y + sp.h;
        int strips = 14;
        float sliceH = (skirtEnd - splitY) / strips;
        float sway = (physSkirtLAng + physSkirtRAng + physApronAng) * 0.33f;
        float centerOffset = (sp.x + sp.w * 0.5f) - ROOT_X;

        for (int i = 0; i < strips; i++) {
            float overlapTop = i == 0 ? 1.5f : 0.8f;
            float worldY = splitY + i * sliceH - overlapTop;
            int srcY = Math.max(0, Math.round(worldY - sp.y));
            int srcH = Math.min(Math.round(sliceH + overlapTop + 1.2f), sp.bmp.getHeight() - srcY);
            if (srcH <= 0) continue;
            float frac = (i + 0.5f) / strips;
            float dx = (float) Math.sin(sway * 1.8) * (frac * frac) * 18f;
            float drawW = sp.w * (1f + Math.abs(sway) * frac * 0.08f);
            srcRect.set(0, srcY, sp.bmp.getWidth(), srcY + srcH);
            dstRect.set(centerOffset - drawW * 0.5f + dx, (sp.y + srcY) - ROOT_Y,
                    centerOffset + drawW * 0.5f + dx, (sp.y + srcY + srcH) - ROOT_Y);
            canvas.drawBitmap(sp.bmp, srcRect, dstRect, bmpPaint);
        }
        canvas.restoreToCount(save);
    }

    private void renderHeadAndFace(Canvas canvas, boolean allowOverlay) {
        SpritePart headSp = parts.get("head_base");
        if (headSp == null || !headSp.ready()) return;

        float sx = 1f + smHeadSquish * 0.4f;
        float sy = 1f - smHeadSquish * 0.5f;
        float skewX = (totalHeadX / 30f) * 0.045f;

        int save = canvas.save();
        canvas.translate(pHeadX, pHeadY);
        canvas.rotate(rotHead / DEG);
        canvas.skew(skewX, 0f);
        canvas.scale(sx, sy);

        boolean isHappy = "happy".equals(autoExpr) || patEnergy > 0.25f;
        boolean isSleepy = "sleepy".equals(autoExpr);
        boolean isTired = "tired".equals(autoExpr);
        float lidClose = isSleepy ? 1f : (isHappy ? 1f : Math.max(blinkVal, isTired ? 0.50f : 0f));

        float eyeLx = 168.0f - HEAD_X, eyeRx = 213.5f - HEAD_X, eyeY = 115.0f - HEAD_Y;
        if (lidClose < 0.35f) {
            drawOpenEye(canvas, true, eyeLx, eyeY);
            drawOpenEye(canvas, false, eyeRx, eyeY);
        } else {
            shapePaint.setShader(null);
            shapePaint.setStyle(Paint.Style.FILL);
            shapePaint.setColor(0xFFFAE5D9);
            dstRect.set(eyeLx - 14.5f, eyeY - 10.5f, eyeLx + 14.5f, eyeY + 10.5f);
            canvas.drawOval(dstRect, shapePaint);
            dstRect.set(eyeRx - 14.5f, eyeY - 10.5f, eyeRx + 14.5f, eyeY + 10.5f);
            canvas.drawOval(dstRect, shapePaint);
        }

        // Foreground head_base
        drawCropped(canvas, headSp, -HEAD_X, -HEAD_Y);

        // Eye expression patches: Happy ^ ^ vs straight-line sleep/blink — — vs half-lidded
        if (lidClose >= 0.78f) {
            SpritePart closedPatch = isHappy ? parts.get("face_closed") : parts.get("face_sleep");
            if (closedPatch == null || !closedPatch.ready()) closedPatch = parts.get("face_closed");
            drawCropped(canvas, closedPatch, -HEAD_X, -HEAD_Y);
        } else if (lidClose >= 0.35f) {
            drawCropped(canvas, parts.get("face_half"), -HEAD_X, -HEAD_Y);
        }

        // Extra rosy blush on pat / shy / eat
        if (allowOverlay && (blushBoost > 0.05f || patEnergy > 0.1f)) {
            float bAlpha = Math.min(0.62f, blushBoost * 0.52f + patEnergy * 0.35f);
            shapePaint.setShader(null);
            shapePaint.setStyle(Paint.Style.FILL);
            shapePaint.setColor(Color.argb((int) (bAlpha * 255), 255, 118, 134));
            dstRect.set(151f - HEAD_X - 13f, 128f - HEAD_Y - 7f, 151f - HEAD_X + 13f, 128f - HEAD_Y + 7f);
            canvas.drawOval(dstRect, shapePaint);
            dstRect.set(232f - HEAD_X - 13f, 128f - HEAD_Y - 7f, 232f - HEAD_X + 13f, 128f - HEAD_Y + 7f);
            canvas.drawOval(dstRect, shapePaint);
        }

        // Lip-sync & action mouth override
        if ("talk_open".equals(mouthMode)) {
            drawCropped(canvas, parts.get("mouth_open"), -HEAD_X, -HEAD_Y);
        } else if ("talk_half".equals(mouthMode)) {
            drawCropped(canvas, parts.get("mouth_half"), -HEAD_X, -HEAD_Y);
        } else if (!"none".equals(mouthMode)) {
            float mx = 191f - HEAD_X, my = 136f - HEAD_Y;
            shapePaint.setShader(null);
            shapePaint.setStyle(Paint.Style.FILL);
            shapePaint.setColor(0xFFFAE5D9);
            dstRect.set(mx - 9f, my - 4.5f, mx + 9f, my + 4.5f);
            canvas.drawOval(dstRect, shapePaint);
            strokePaint.setColor(0xFF9E6B62);
            strokePaint.setStrokeWidth(1.4f);
            if ("chew".equals(mouthMode)) {
                shapePaint.setColor(0xFFEF9A92);
                dstRect.set(mx - 4.2f, my - 3.0f, mx + 4.2f, my + 4.0f);
            } else if ("open".equals(mouthMode)) {
                shapePaint.setColor(0xFFE38C84);
                dstRect.set(mx - 3.8f, my - 3.5f, mx + 3.8f, my + 5.2f);
            } else {
                shapePaint.setColor(0xFFE6A49C);
                dstRect.set(mx - 4.4f, my - 1.8f, mx + 4.4f, my + 3.6f);
            }
            canvas.drawOval(dstRect, shapePaint);
            canvas.drawOval(dstRect, strokePaint);
        }

        canvas.restoreToCount(save);
    }

    private void drawOpenEye(Canvas canvas, boolean isLeft, float ex, float ey) {
        int save = canvas.save();
        clipPath.reset();
        dstRect.set(ex - 14.5f, ey - 10.5f, ex + 14.5f, ey + 10.5f);
        clipPath.addOval(dstRect, Path.Direction.CW);
        canvas.clipPath(clipPath);

        shapePaint.setStyle(Paint.Style.FILL);
        shapePaint.setShader(isLeft ? scleraGradL : scleraGradR);
        canvas.drawRect(ex - 16f, ey - 12f, ex + 16f, ey + 12f, shapePaint);

        SpritePart iris = parts.get(isLeft ? "irisL" : "irisR");
        if (iris != null && iris.ready()) {
            float maxLeft = isLeft ? 4.0f : 2.1f;
            float maxRight = isLeft ? 2.1f : 4.0f;
            float dx = (smoothLookX < 0f ? smoothLookX * maxLeft : smoothLookX * maxRight) * 1.24f;
            float dy = (smoothLookY < 0f ? smoothLookY * 1.4f : smoothLookY * 1.6f) * 1.24f;
            drawCropped(canvas, iris, -HEAD_X + dx, -HEAD_Y + dy);
        }

        shapePaint.setShader(isLeft ? lidShadowGradL : lidShadowGradR);
        canvas.drawRect(ex - 16f, ey - 12f, ex + 16f, ey, shapePaint);
        shapePaint.setShader(null);
        canvas.restoreToCount(save);
    }

    private void drawCropped(Canvas canvas, SpritePart sp, float ox, float oy) {
        if (sp == null || !sp.ready()) return;
        dstRect.set(sp.x + ox, sp.y + oy, sp.x + ox + sp.w, sp.y + oy + sp.h);
        canvas.drawBitmap(sp.bmp, null, dstRect, bmpPaint);
    }

    private void drawSpriteAtBone(Canvas canvas, SpritePart sp,
                                  float pivRestX, float pivRestY, float pivNowX, float pivNowY, float angleRad) {
        int save = canvas.save();
        canvas.translate(pivNowX, pivNowY);
        canvas.rotate(angleRad / DEG);
        dstRect.set(sp.x - pivRestX, sp.y - pivRestY, sp.x - pivRestX + sp.w, sp.y - pivRestY + sp.h);
        canvas.drawBitmap(sp.bmp, null, dstRect, bmpPaint);
        canvas.restoreToCount(save);
    }

    private void spawnParticle(float x, float y, String text, int color) {
        for (Particle p : particles) {
            if (!p.active) {
                p.active = true;
                p.x = x; p.y = y;
                p.vx = (random.nextFloat() - 0.5f) * 18f;
                p.vy = -26f - random.nextFloat() * 14f;
                p.life = 1.0f;
                p.text = text;
                p.color = color;
                return;
            }
        }
    }

    private void renderParticles(Canvas canvas, float dt) {
        textPaint.setTextSize(18f);
        for (Particle p : particles) {
            if (!p.active) continue;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.life -= dt * 0.9f;
            if (p.life <= 0f) { p.active = false; continue; }
            int a = Math.max(0, Math.min(255, (int) (p.life * 255)));
            textPaint.setColor((p.color & 0x00FFFFFF) | (a << 24));
            canvas.drawText(p.text, p.x, p.y, textPaint);
        }
    }

    void release() {
        ready = false;
        for (SpritePart sp : parts.values()) {
            if (sp != null && sp.bmp != null && !sp.bmp.isRecycled()) sp.bmp.recycle();
        }
        parts.clear();
    }

    private static float rotX(float dx, float dy, float rad) {
        return (float) (dx * Math.cos(rad) - dy * Math.sin(rad));
    }
    private static float rotY(float dx, float dy, float rad) {
        return (float) (dx * Math.sin(rad) + dy * Math.cos(rad));
    }
    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
