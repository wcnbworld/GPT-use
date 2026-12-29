package com.requiem.pet;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;

/**
 * Native Android Canvas Live2D-style renderer for the independent Q-style chibi head overlay pet.
 * Supports 13 front layers + 3-layer gaze-tracked 3/4 left & right heads, full-stance real-time
 * eye tracking, pure-black blinking, spring accessory physics, 2D directional jumps, seamless
 * 3-stage edge dock/peek/pop-out, touch emotion combos, cookie-eating, and AI reply reactions.
 */
final class ChibiHeadLive2dRenderer {
    private static final String ASSET_DIR = "chibi-head-live2d";

    static final String FACING_FRONT = "front";
    static final String FACING_LEFT = "left";
    static final String FACING_RIGHT = "right";

    static final String MOTION_HAPPY = "happy";
    static final String MOTION_IMPATIENT = "impatient";
    static final String MOTION_ANGRY = "angry";
    static final String MOTION_DISGUST = "disgust";
    static final String MOTION_EAT = "eat";
    static final String MOTION_WINK = "wink";
    static final String MOTION_NOD = "nod";
    static final String MOTION_SHAKE = "shake";
    static final String MOTION_SURPRISED = "surprised";
    static final String MOTION_SHY = "shy";
    static final String MOTION_SLEEPY = "sleepy";
    static final String MOTION_JUMP_LEFT = "jumpLeft";
    static final String MOTION_JUMP_RIGHT = "jumpRight";
    static final String MOTION_JUMP_UP_LEFT = "jumpUpLeft";
    static final String MOTION_JUMP_UP_RIGHT = "jumpUpRight";
    static final String MOTION_JUMP_DOWN_LEFT = "jumpDownLeft";
    static final String MOTION_JUMP_DOWN_RIGHT = "jumpDownRight";
    static final String MOTION_POP_OUT_LEFT = "popOutLeft";
    static final String MOTION_POP_OUT_RIGHT = "popOutRight";

    private static final class Layer {
        String id;
        Bitmap bmp;
        float x, y, w, h, pivotX, pivotY;
    }

    private static final class EyeBox {
        float x, y, w, h;
    }

    private static final class ScleraBox {
        float cx, cy, rx, ry;
    }

    private static final class SideHead {
        Bitmap baseBmp, closedBmp, irisBmp, lashBmp;
        float x, y, w, h;
        final List<EyeBox> eyes = new ArrayList<>();
        final List<ScleraBox> scleraBoxes = new ArrayList<>();
        boolean ready() { return baseBmp != null && irisBmp != null && lashBmp != null; }
    }

    private static final class Particle {
        int type; // 0=sparkle, 1=heart, 2=anger, 3=sweat, 4=crumb, 5=zzz
        float x, y, vx, vy, size, life, maxLife, phase, gravity;
    }

    private static final class MotionOut {
        float headX, headY, angleZ, offsetX, offsetY, squashX, squashY;
        float eyeOpenR = 1f, eyeOpenL = 1f, lidTilt = 0f, eyeShiftX, eyeShiftY;
        float flatEyes, blushBoost, mouthOpen, browY;
        float turnRightBlend, turnLeftBlend;
        int browMode; // 0=normal, 1=furrow, 2=angry, 3=disgust
        boolean hasCookie;
        float cookieX, cookieY, cookieScale, cookieAlpha, cookieBite;
        int popOutSide = -1; // -1=none, 0=left, 1=right
        float popOutProgress, popOutWindup, popOutArcY;
    }

    private final Context appContext;
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint drawPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dstRect = new RectF();
    private final RectF tmpRect = new RectF();
    private final Path clipPath = new Path();
    private final Path eyePath = new Path();
    private final float[] gazeBuf = new float[2];
    private final Random random = new Random();
    private final MotionOut motionOut = new MotionOut();

    private float canvasW = 1351f, canvasH = 1164f;
    private final List<Layer> layers = new ArrayList<>();
    private final SideHead turnRight = new SideHead();
    private final SideHead turnLeft = new SideHead();
    private final List<Particle> particles = new ArrayList<>();

    private boolean loaded;
    private boolean loadFailed;

    // Persistent idle & edge state
    private String idleFacing = FACING_FRONT;
    private String activeMotion;
    private long motionStartMs;
    private long motionDurationMs;

    private float currEyeX, currEyeY;
    private float currHeadX, currHeadY;
    private float currRightBlend, currLeftBlend;
    private float currEdgeBlend, edgeSlide;
    private int lastEdgeSide; // 0=left, 1=right
    private boolean wasDocked;

    // Blink & sleep
    private float blinkVal = 1f;
    private int blinkPhase; // 0=open, 1=closing, 2=opening
    private long nextBlinkAtMs;
    private long lastInteractionMs;
    private boolean sleepy;

    // Spring physics for bow & wheat
    private float bowPos, bowVel;
    private float wheatPos, wheatVel;
    private float prevHeadAngleDeg;
    private float dragVelX, dragTiltDeg;
    private long lastTickMs;

    // Rapid-tap emotion tracking & idle autonomy
    private static final String[] TAP_CYCLE_MOTIONS = {
            MOTION_HAPPY, MOTION_WINK, MOTION_SHY, MOTION_SURPRISED,
            MOTION_EAT, MOTION_DISGUST, MOTION_NOD, MOTION_SHAKE
    };
    private final long[] recentTapMs = new long[8];
    private int recentTapCount;
    private int tapCycleIndex;
    private long impatientCooldownUntilMs;
    private long nextCookieAtMs;
    private long sideFacingSinceMs;
    private long nextReturnFrontAtMs;
    private long nextZzzAtMs;
    private long lastDrawAtMs;
    private long eatCrumbsStage;
    private float saccadeX, saccadeY;
    private long nextSaccadeAtMs;

    ChibiHeadLive2dRenderer(Context context) {
        this.appContext = context.getApplicationContext();
        long now = SystemClock.uptimeMillis();
        this.lastTickMs = now;
        this.lastInteractionMs = now;
        this.nextBlinkAtMs = now + 2200L;
        this.nextCookieAtMs = now + 180_000L + random.nextInt(120_000);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
    }

    boolean ensureLoaded() {
        if (loaded) return true;
        if (loadFailed) return false;
        try {
            AssetManager am = appContext.getAssets();
            JSONObject manifest = new JSONObject(readAssetText(am, ASSET_DIR + "/manifest.json"));
            canvasW = (float) manifest.optDouble("canvasW", 1351.0);
            canvasH = (float) manifest.optDouble("canvasH", 1164.0);
            JSONArray arr = manifest.getJSONArray("layers");
            layers.clear();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Layer l = new Layer();
                l.id = o.getString("id");
                l.x = (float) o.getDouble("x");
                l.y = (float) o.getDouble("y");
                l.w = (float) o.getDouble("w");
                l.h = (float) o.getDouble("h");
                l.pivotX = (float) o.optDouble("pivotX", l.x + l.w * 0.5);
                l.pivotY = (float) o.optDouble("pivotY", l.y + l.h * 0.5);
                l.bmp = decodeAssetBitmap(am, ASSET_DIR + "/" + o.getString("file"));
                if (l.bmp != null) layers.add(l);
            }
            loadSideHead(am, manifest.getJSONObject("turnRight"), turnRight);
            loadSideHead(am, manifest.getJSONObject("turnLeft"), turnLeft);
            loaded = !layers.isEmpty() && turnRight.ready() && turnLeft.ready();
            if (!loaded) loadFailed = true;
            return loaded;
        } catch (Throwable ignored) {
            loadFailed = true;
            return false;
        }
    }

    private void loadSideHead(AssetManager am, JSONObject o, SideHead out) throws Exception {
        out.x = (float) o.getDouble("x");
        out.y = (float) o.getDouble("y");
        out.w = (float) o.getDouble("w");
        out.h = (float) o.getDouble("h");
        out.baseBmp = decodeAssetBitmap(am, ASSET_DIR + "/" + o.getString("baseFile"));
        String closedFile = o.optString("closedFile", "");
        out.closedBmp = closedFile.isEmpty() ? null : decodeAssetBitmap(am, ASSET_DIR + "/" + closedFile);
        out.irisBmp = decodeAssetBitmap(am, ASSET_DIR + "/" + o.getString("irisFile"));
        out.lashBmp = decodeAssetBitmap(am, ASSET_DIR + "/" + o.getString("lashFile"));
        out.eyes.clear();
        JSONArray es = o.optJSONArray("eyes");
        if (es != null) {
            for (int i = 0; i < es.length(); i++) {
                JSONObject e = es.getJSONObject(i);
                EyeBox eb = new EyeBox();
                eb.x = (float) e.getDouble("x");
                eb.y = (float) e.getDouble("y");
                eb.w = (float) e.getDouble("w");
                eb.h = (float) e.getDouble("h");
                out.eyes.add(eb);
            }
        }
        out.scleraBoxes.clear();
        JSONArray sbs = o.optJSONArray("scleraBoxes");
        if (sbs != null) {
            for (int i = 0; i < sbs.length(); i++) {
                JSONObject sb = sbs.getJSONObject(i);
                ScleraBox box = new ScleraBox();
                box.cx = (float) sb.getDouble("cx");
                box.cy = (float) sb.getDouble("cy");
                box.rx = (float) sb.getDouble("rx");
                box.ry = (float) sb.getDouble("ry");
                out.scleraBoxes.add(box);
            }
        }
    }

    private static String readAssetText(AssetManager am, String path) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = am.open(path);
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }
        return sb.toString();
    }

    private static Bitmap decodeAssetBitmap(AssetManager am, String path) {
        try (InputStream is = am.open(path)) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeStream(is, null, opts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    String currentFacing() { return idleFacing; }

    boolean isBusyWithMotion() { return activeMotion != null; }

    void noteInteraction(long now) {
        lastInteractionMs = now;
        sleepy = false;
    }

    void beginDrag(boolean fromDock,int side) {
        // A drag can also end before the next draw. Reset here, not in the frame loop.
        dragVelX=dragTiltDeg=0f;
        if(fromDock || wasDocked || currEdgeBlend>0.005f ||
                MOTION_POP_OUT_LEFT.equals(activeMotion) || MOTION_POP_OUT_RIGHT.equals(activeMotion)) {
            activeMotion=null;
            currEdgeBlend=edgeSlide=0f;
            wasDocked=false;
            idleFacing=side==0?FACING_RIGHT:FACING_LEFT;
            currRightBlend=side==0?1f:0f;
            currLeftBlend=side==1?1f:0f;
            sideFacingSinceMs=SystemClock.uptimeMillis();
            nextReturnFrontAtMs=sideFacingSinceMs+16000L;
        }
    }

    void onDragMove(float dxPx) {
        long now = SystemClock.uptimeMillis();
        noteInteraction(now);
        dragVelX = Math.max(-45f, Math.min(45f, dxPx * 0.75f));
    }

    void onDragReleased() {
        dragVelX = 0f;
    }

    /** Triggered on single tap when NOT docked; cycles expressions cleanly and avoids infinite angry lock. */
    void onSingleTap(float normY, boolean expressionOverlay) {
        long now = SystemClock.uptimeMillis();
        noteInteraction(now);
        // Track deliberate single-tap timestamps in a 5-second rolling window (distinct from 200ms multi-tap gestures)
        int keep = 0;
        for (int i = 0; i < recentTapCount; i++) {
            if (now - recentTapMs[i] <= 5000L) recentTapMs[keep++] = recentTapMs[i];
        }
        if (keep < recentTapMs.length) recentTapMs[keep++] = now;
        else {
            System.arraycopy(recentTapMs, 1, recentTapMs, 0, recentTapMs.length - 1);
            recentTapMs[recentTapMs.length - 1] = now;
        }
        recentTapCount = keep;

        // After impatient, 2 more quick taps triggers angry ONCE, then resets cooldown cleanly (no infinite loop!)
        if (now < impatientCooldownUntilMs && recentTapCount >= 2) {
            playMotion(MOTION_ANGRY, expressionOverlay);
            impatientCooldownUntilMs = 0L;
            recentTapCount = 0;
            return;
        }
        if (recentTapCount >= 4) {
            playMotion(MOTION_IMPATIENT, expressionOverlay);
            impatientCooldownUntilMs = now + 12_000L;
            recentTapCount = 0;
            return;
        }
        String nextMotion = TAP_CYCLE_MOTIONS[tapCycleIndex % TAP_CYCLE_MOTIONS.length];
        tapCycleIndex++;
        if (normY > 0.66f && MOTION_HAPPY.equals(nextMotion)) {
            nextMotion = MOTION_DISGUST;
        }
        bowVel += 90f;
        wheatVel -= 90f;
        playMotion(nextMotion, expressionOverlay);
    }

    /** Triggered when an AI reply arrives so the chibi head reacts contextually. */
    void onAiReply(String replyText, boolean expressionOverlay) {
        long now = SystemClock.uptimeMillis();
        noteInteraction(now);
        if (replyText == null) return;
        if (containsAny(replyText, "饼干", "饿", "零食", "奶茶", "好吃", "投喂", "吃点")) {
            playMotion(MOTION_EAT, expressionOverlay);
        } else if (containsAny(replyText, "生气", "发怒", "讨厌", "气死", "别惹")) {
            playMotion(MOTION_ANGRY, expressionOverlay);
        } else if (containsAny(replyText, "嫌弃", "无语", "切~", "笨蛋", "哼")) {
            playMotion(MOTION_DISGUST, expressionOverlay);
        } else if (containsAny(replyText, "惊讶", "哇", "居然", "真的吗", "吓一跳", "天哪")) {
            playMotion(MOTION_SURPRISED, expressionOverlay);
        } else if (containsAny(replyText, "害羞", "不好意思", "脸红", "夸我")) {
            playMotion(MOTION_SHY, expressionOverlay);
        } else if (containsAny(replyText, "秘密", "调皮", "眨眼", "嘿嘿")) {
            playMotion(MOTION_WINK, expressionOverlay);
        } else if (containsAny(replyText, "不行", "不要", "才不是", "不可以", "没门")) {
            playMotion(MOTION_SHAKE, expressionOverlay);
        } else if (containsAny(replyText, "好的", "没问题", "当然", "嗯嗯", "收到", "答应")) {
            playMotion(MOTION_NOD, expressionOverlay);
        } else if (containsAny(replyText, "困", "晚安", "想睡", "打盹")) {
            playMotion(MOTION_SLEEPY, expressionOverlay);
        } else if (containsAny(replyText, "开心", "喜欢", "谢谢", "可爱", "棒", "厉害", "哈哈")) {
            playMotion(MOTION_HAPPY, expressionOverlay);
        }
    }

    private static boolean containsAny(String text, String... keys) {
        for (String k : keys) if (text.contains(k)) return true;
        return false;
    }

    void playMotion(String motionId, boolean expressionOverlay) {
        if (motionId == null) return;
        long now = SystemClock.uptimeMillis();
        noteInteraction(now);
        activeMotion = motionId;
        motionStartMs = now;
        eatCrumbsStage = 0;
        switch (motionId) {
            case MOTION_HAPPY:
                motionDurationMs = 1750L;
                if (expressionOverlay) spawnParticles(1, 5, 0f, -190f);
                break;
            case MOTION_IMPATIENT:
                motionDurationMs = 2000L;
                if (expressionOverlay) spawnParticles(2, 3, 180f, -220f);
                break;
            case MOTION_ANGRY:
                motionDurationMs = 2200L;
                if (expressionOverlay) spawnParticles(2, 5, 190f, -240f);
                break;
            case MOTION_DISGUST:
                motionDurationMs = 2000L;
                if (expressionOverlay) spawnParticles(3, 2, -210f, -160f);
                break;
            case MOTION_EAT:
                motionDurationMs = 2900L;
                break;
            case MOTION_WINK:
                motionDurationMs = 1500L;
                if (expressionOverlay) spawnParticles(0, 3, -150f, -200f);
                break;
            case MOTION_NOD:
                motionDurationMs = 1600L;
                break;
            case MOTION_SHAKE:
                motionDurationMs = 1700L;
                break;
            case MOTION_SURPRISED:
                motionDurationMs = 1650L;
                if (expressionOverlay) spawnParticles(0, 4, 0f, -230f);
                break;
            case MOTION_SHY:
                motionDurationMs = 2600L;
                if (expressionOverlay) spawnParticles(1, 4, 0f, -180f);
                break;
            case MOTION_SLEEPY:
                motionDurationMs = 3400L;
                if (expressionOverlay) spawnParticles(5, 2, 210f, -240f);
                break;
            case MOTION_JUMP_LEFT:
            case MOTION_JUMP_RIGHT:
                motionDurationMs = 1150L;
                idleFacing = MOTION_JUMP_RIGHT.equals(motionId) ? FACING_RIGHT : FACING_LEFT;
                sideFacingSinceMs = now;
                nextReturnFrontAtMs = now + 16_000L + random.nextInt(10_000);
                break;
            case MOTION_JUMP_UP_LEFT:
            case MOTION_JUMP_UP_RIGHT:
                motionDurationMs = 1150L;
                idleFacing = MOTION_JUMP_UP_RIGHT.equals(motionId) ? FACING_RIGHT : FACING_LEFT;
                sideFacingSinceMs = now;
                nextReturnFrontAtMs = now + 16_000L + random.nextInt(10_000);
                break;
            case MOTION_JUMP_DOWN_LEFT:
            case MOTION_JUMP_DOWN_RIGHT:
                motionDurationMs = 1100L;
                idleFacing = MOTION_JUMP_DOWN_RIGHT.equals(motionId) ? FACING_RIGHT : FACING_LEFT;
                sideFacingSinceMs = now;
                nextReturnFrontAtMs = now + 16_000L + random.nextInt(10_000);
                break;
            case MOTION_POP_OUT_LEFT:
            case MOTION_POP_OUT_RIGHT:
                motionDurationMs = 1050L;
                // Left edge uses turnRightSprite continuously; Right edge uses turnLeftSprite continuously -> ZERO swap!
                idleFacing = MOTION_POP_OUT_LEFT.equals(motionId) ? FACING_RIGHT : FACING_LEFT;
                currEdgeBlend = 0f;
                edgeSlide = 0f;
                sideFacingSinceMs = now;
                nextReturnFrontAtMs = now + 18_000L + random.nextInt(10_000);
                break;
            default:
                motionDurationMs = 1500L;
                break;
        }
    }

    /** Called by PetService when starting a 2D wander jump; returns total duration in ms. */
    long startWanderJump(int dirX, int dirY) {
        String motion;
        if (dirX < 0) motion = MOTION_JUMP_LEFT;
        else if (dirX > 0) motion = MOTION_JUMP_RIGHT;
        else {
            boolean useRight = FACING_RIGHT.equals(idleFacing) || (FACING_FRONT.equals(idleFacing) && random.nextBoolean());
            if (dirY < 0) motion = useRight ? MOTION_JUMP_UP_RIGHT : MOTION_JUMP_UP_LEFT;
            else motion = useRight ? MOTION_JUMP_DOWN_RIGHT : MOTION_JUMP_DOWN_LEFT;
        }
        playMotion(motion, false);
        return motionDurationMs;
    }

    /** Called when popping out from docked half-peek to full screen idle. */
    void startPopOutFromEdge(int dockSide) {
        playMotion(dockSide == 0 ? MOTION_POP_OUT_LEFT : MOTION_POP_OUT_RIGHT, false);
    }

    private void spawnParticles(int type, int count, float originX, float originY) {
        for (int i = 0; i < count; i++) {
            if (particles.size() >= 24) particles.remove(0);
            Particle p = new Particle();
            p.type = type;
            p.x = originX + (random.nextFloat() - 0.5f) * 180f;
            p.y = originY + (random.nextFloat() - 0.5f) * 80f;
            p.vx = (random.nextFloat() - 0.5f) * 70f;
            p.vy = type == 4 ? (-80f - random.nextFloat() * 90f) : (-95f - random.nextFloat() * 65f);
            p.gravity = type == 4 ? 460f : 0f;
            p.size = type == 4 ? (16f + random.nextFloat() * 10f) : (78f + random.nextFloat() * 34f);
            p.life = 0f;
            p.maxLife = type == 4 ? 0.75f : (1.25f + random.nextFloat() * 0.45f);
            p.phase = random.nextFloat() * 6.283f;
            particles.add(p);
        }
    }

    /** Main 60fps draw entry point called from PetView.onDraw(). Populates hitBounds for accurate touch mask. */
    void draw(Canvas canvas, int viewW, int viewH, float baseSizePx, int winX, int winY, int screenW, int screenH,
              String dockMode, int dockSide, boolean dragging, boolean speaking,
              boolean eyeTracking, boolean naturalBlink, boolean expressionOverlay,
              boolean audioLipSync, boolean reduceMotion, RectF hitBounds) {
        if (!ensureLoaded()) return;

        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastTickMs) / 1000f));
        lastTickMs = now;
        lastDrawAtMs = now;
        float t = now / 1000f;

        boolean isDocked = "head".equals(dockMode) || "half".equals(dockMode);
        if (isDocked) {
            lastEdgeSide = dockSide;
            if (!wasDocked) {
                // Snap immediately into docked side-head pose on frame 1 -> ZERO tiny-head flash!
                activeMotion = null;
                currEdgeBlend = 1f;
                edgeSlide = "half".equals(dockMode) ? 1f : 0f;
                currRightBlend = dockSide == 0 ? 1f : 0f;
                currLeftBlend = dockSide == 1 ? 1f : 0f;
            }
        }
        wasDocked = isDocked;

        // 1. Sleep / night doze & idle autonomy
        if (!isDocked && !dragging && !speaking && activeMotion == null && !reduceMotion) {
            Calendar cal = Calendar.getInstance();
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            int minute = cal.get(Calendar.MINUTE);
            boolean isLateNight = hour >= 23 || hour < 6 || (hour == 6 && minute <= 30);
            if ((isLateNight && now - lastInteractionMs > 45_000L) || (now - lastInteractionMs > 300_000L)) {
                sleepy = true;
            }
            // Occasional cookie egg every 3-5 min (higher chance around meal hours)
            if (!sleepy && now >= nextCookieAtMs) {
                boolean mealTime = (hour >= 11 && hour <= 13) || (hour >= 17 && hour <= 20);
                nextCookieAtMs = now + (mealTime ? 150_000L : 240_000L) + random.nextInt(120_000);
                if (random.nextFloat() < (mealTime ? 0.55f : 0.30f)) {
                    playMotion(MOTION_EAT, expressionOverlay);
                }
            }
            // Naturally keep left/right/front facing; occasionally switch randomly among all 3 stances
            if (!sleepy && nextReturnFrontAtMs > 0 && now >= nextReturnFrontAtMs) {
                nextReturnFrontAtMs = now + 22_000L + random.nextInt(18_000);
                if (random.nextFloat() < 0.25f) {
                    int pick = random.nextInt(3);
                    idleFacing = pick == 0 ? FACING_FRONT : (pick == 1 ? FACING_LEFT : FACING_RIGHT);
                }
            }
        } else if (speaking || dragging) {
            sleepy = false;
        }

        if (sleepy && expressionOverlay && now >= nextZzzAtMs) {
            nextZzzAtMs = now + 1850L;
            spawnParticles(5, 1, 210f, -240f);
        }

        // 2. Natural blinking (pure black lashes!)
        if (naturalBlink && !sleepy && !reduceMotion) {
            if (blinkPhase == 0 && now >= nextBlinkAtMs) blinkPhase = 1;
            if (blinkPhase == 1) {
                blinkVal -= dt * 11.5f;
                if (blinkVal <= 0f) { blinkVal = 0f; blinkPhase = 2; }
            } else if (blinkPhase == 2) {
                blinkVal += dt * 9.5f;
                if (blinkVal >= 1f) {
                    blinkVal = 1f;
                    blinkPhase = 0;
                    nextBlinkAtMs = now + 2600L + random.nextInt(2800);
                }
            }
        } else {
            blinkVal = sleepy ? 0f : 1f;
            blinkPhase = 0;
        }

        // 3. Evaluate active motion
        evaluateMotion(now, expressionOverlay);
        MotionOut m = motionOut;

        // 4. Real-time global gaze tracking across ALL stances + natural idle saccades when no external coords arrive
        float rawMouseX = 0f, rawMouseY = 0f;
        boolean hasLiveGaze = false;
        if (eyeTracking && !sleepy && activeMotion == null && PetLiveEffects.readGlobalGaze(now, gazeBuf)) {
            float petCenterX = winX + viewW * 0.5f;
            float petCenterY = winY + viewH * 0.5f;
            float dx = (gazeBuf[0] - petCenterX) / Math.max(80f, screenW * 0.28f);
            float dy = (gazeBuf[1] - petCenterY) / Math.max(80f, screenH * 0.24f);
            rawMouseX = clamp(dx, -1f, 1f);
            rawMouseY = clamp(dy, -1f, 1f);
            hasLiveGaze = true;
            nextSaccadeAtMs = now + 2600L + random.nextInt(2200);
        } else if (eyeTracking && !sleepy && activeMotion == null && !reduceMotion) {
            // Natural idle saccades when in third-party apps without touch coordinates
            if (now >= nextSaccadeAtMs) {
                nextSaccadeAtMs = now + 2200L + random.nextInt(2600);
                if (random.nextFloat() < 0.35f) {
                    saccadeX = 0f;
                    saccadeY = 0f;
                } else if (isDocked) {
                    saccadeX = (random.nextFloat() * 2f - 1f) * 0.55f;
                    saccadeY = -0.62f + random.nextFloat() * 0.75f;
                } else {
                    saccadeX = (random.nextFloat() * 2f - 1f) * 0.68f;
                    saccadeY = -0.42f + random.nextFloat() * 0.77f;
                }
            }
            rawMouseX = saccadeX;
            rawMouseY = saccadeY;
        }
        float mouseGazeX = 0f, mouseGazeY = 0f;
        if (eyeTracking && !sleepy && activeMotion == null) {
            if (isDocked && hasLiveGaze) {
                // Rotate screen gaze vector into the ±78° tilted head's local coordinates!
                float edgeAngDeg = dockSide == 0 ? 78f : -78f;
                double invRad = Math.toRadians(-edgeAngDeg);
                float cA = (float) Math.cos(invRad), sA = (float) Math.sin(invRad);
                mouseGazeX = (rawMouseX * cA - rawMouseY * sA) * 0.78f;
                mouseGazeY = (rawMouseX * sA + rawMouseY * cA) * 0.78f;
            } else {
                mouseGazeX = rawMouseX;
                mouseGazeY = rawMouseY;
            }
        }
        float targetEyeX = clamp(mouseGazeX + m.eyeShiftX, -1f, 1f);
        float targetEyeY = clamp(mouseGazeY + m.eyeShiftY, -1f, 1f);
        float eyeSpeed = MOTION_EAT.equals(activeMotion) ? 24f : (hasLiveGaze ? 14f : 7.5f);
        currEyeX += (targetEyeX - currEyeX) * Math.min(1f, dt * eyeSpeed);
        currEyeY += (targetEyeY - currEyeY) * Math.min(1f, dt * eyeSpeed);

        // 5. Edge blend & side-head blend (strictly continuous: left edge = turnRight, right edge = turnLeft!)
        float targetEdgeBlend = (activeMotion == null && isDocked) ? 1f : 0f;
        float targetEdgeSlide = "half".equals(dockMode) ? 1f : 0f;
        if (activeMotion == null) {
            currEdgeBlend += (targetEdgeBlend - currEdgeBlend) * Math.min(1f, dt * 11f);
            edgeSlide += (targetEdgeSlide - edgeSlide) * Math.min(1f, dt * 12f);
        }

        float idleRight = (activeMotion == null && ((isDocked && dockSide == 0) || (!isDocked && FACING_RIGHT.equals(idleFacing)))) ? 1f : 0f;
        float idleLeft = (activeMotion == null && ((isDocked && dockSide == 1) || (!isDocked && FACING_LEFT.equals(idleFacing)))) ? 1f : 0f;
        float targetRightBlend = Math.max(m.turnRightBlend, idleRight);
        float targetLeftBlend = targetRightBlend < 0.5f ? Math.max(m.turnLeftBlend, idleLeft) : 0f;
        currRightBlend += (targetRightBlend - currRightBlend) * Math.min(1f, dt * 12f);
        currLeftBlend += (targetLeftBlend - currLeftBlend) * Math.min(1f, dt * 12f);

        float targetHeadX = (eyeTracking && !sleepy && activeMotion == null && !isDocked && FACING_FRONT.equals(idleFacing) ? rawMouseX * 0.45f : 0f) + m.headX;
        float targetHeadY = (eyeTracking && !sleepy && activeMotion == null && !isDocked ? rawMouseY * 0.35f : 0f) + m.headY;
        currHeadX += (clamp(targetHeadX, -1.5f, 1.5f) - currHeadX) * Math.min(1f, dt * 10f);
        currHeadY += (clamp(targetHeadY, -1.2f, 1.2f) - currHeadY) * Math.min(1f, dt * 10f);

        // Drag inertia tilt
        float targetDragTilt = dragging ? clamp(dragVelX * 0.42f, -14f, 14f) : 0f;
        dragTiltDeg += (targetDragTilt - dragTiltDeg) * Math.min(1f, dt * 12f);
        dragVelX *= (float) Math.pow(0.05, dt);

        // Breathing, sway & spring physics
        float breath = reduceMotion ? 0f : (float) Math.sin(t * (sleepy ? 1.25f : 2.1f));
        float sway = reduceMotion ? 0f : (float) Math.sin(t * (sleepy ? 0.7f : 1.35f));
        float headAngleDeg = sway * 1.8f + m.angleZ + dragTiltDeg;
        float headVel = (headAngleDeg - prevHeadAngleDeg) / Math.max(0.008f, dt);
        prevHeadAngleDeg = headAngleDeg;

        bowVel += (-headVel * 0.38f + sway * 14f - 140f * bowPos - 10f * bowVel) * dt;
        bowPos = clamp(bowPos + bowVel * dt, -18f, 18f);
        wheatVel += (headVel * 0.34f - sway * 12f - 140f * wheatPos - 10f * wheatVel) * dt;
        wheatPos = clamp(wheatPos + wheatVel * dt, -18f, 18f);

        // Update particles
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.life += dt;
            if (p.life >= p.maxLife) { particles.remove(i); continue; }
            p.vy += p.gravity * dt;
            p.x += p.vx * dt + (p.gravity == 0f ? (float) Math.sin(t * 4f + p.phase) * 14f * dt : 0f);
            p.y += p.vy * dt;
        }

        // 6. Compute viewport transform: compact scale & deeper edge tuck when docked so big head occupies far less edge area, smoothly restoring to 100% on pop-out!
        float safeBase = Math.max(48f, baseSizePx);
        float dockScaleMul = 1f;
        if (m.popOutSide >= 0) {
            dockScaleMul = 0.76f + 0.24f * m.popOutProgress;
        } else if (currEdgeBlend > 0.005f) {
            dockScaleMul = 1f - 0.24f * currEdgeBlend;
        }
        float fitScale = (safeBase * 0.88f * dockScaleMul) / canvasW;
        float cx = viewW * 0.5f;
        float cy = viewH * 0.54f;
        float drawOriginX = cx + m.offsetX * fitScale;
        float drawOriginY = cy + m.offsetY * fitScale;
        float totalAngleDeg = headAngleDeg;

        if (m.popOutSide >= 0) {
            float prog = m.popOutProgress;
            float startAng = m.popOutSide == 0 ? 78f : -78f;
            float peekDepth = 50f + m.popOutWindup;
            float[] edgeOrigin = computeEdgeOrigin(m.popOutSide, peekDepth, startAng, fitScale, viewW, viewH);
            drawOriginX = edgeOrigin[0] + (drawOriginX - edgeOrigin[0]) * prog;
            drawOriginY = edgeOrigin[1] + (drawOriginY - edgeOrigin[1]) * prog + m.popOutArcY * fitScale;
            totalAngleDeg = startAng * (1f - prog) + headAngleDeg;
        } else if (currEdgeBlend > 0.005f) {
            float b = currEdgeBlend;
            float edgeAng = lastEdgeSide == 0 ? 78f : -78f;
            float depthModelPx = -175f + edgeSlide * 225f;
            float[] edgeOrigin = computeEdgeOrigin(lastEdgeSide, depthModelPx, edgeAng, fitScale, viewW, viewH);
            drawOriginX = drawOriginX + (edgeOrigin[0] - drawOriginX) * b;
            drawOriginY = drawOriginY + (edgeOrigin[1] - drawOriginY) * b;
            totalAngleDeg = headAngleDeg + edgeAng * b;
        }

        // Voice / AI reply mouth level
        float lipOpen = m.mouthOpen;
        if (speaking && activeMotion == null) {
            if (audioLipSync && SpeechMouthLevel.isFresh(now)) {
                lipOpen = Math.max(lipOpen, clamp(SpeechMouthLevel.level(now) * 1.45f, 0f, 1f));
            } else {
                lipOpen = Math.max(lipOpen, 0.25f + 0.55f * Math.abs((float) Math.sin(t * 14.5f)));
            }
        }

        float openR = (sleepy || m.flatEyes > 0.45f) ? 0f : clamp(blinkVal * m.eyeOpenR, 0f, 1f);
        float openL = (sleepy || m.flatEyes > 0.45f) ? 0f : clamp(blinkVal * m.eyeOpenL, 0f, 1f);
        boolean isClosedR = (openR < 0.16f) || (m.flatEyes > 0.45f) || sleepy;
        boolean isClosedL = (openL < 0.16f) || (m.flatEyes > 0.45f) || sleepy;

        float trBlend = currRightBlend;
        float tlBlend = currLeftBlend;
        float frontAlpha = Math.max(0f, 1f - Math.max(trBlend, tlBlend));

        // 7. Draw Front 13-Layer Head
        if (frontAlpha > 0.01f) {
            drawFrontHead(canvas, frontAlpha, drawOriginX, drawOriginY, fitScale, totalAngleDeg,
                    breath, m, openR, openL, isClosedR, isClosedL, lipOpen, expressionOverlay);
        }

        // 8. Draw 3/4 Side Heads (3-layer gaze stack + subtle head follow + pure-black blink)
        if (trBlend > 0.01f) {
            drawSideHead(canvas, trBlend, turnRight, true, drawOriginX, drawOriginY, fitScale,
                    totalAngleDeg, breath, m, isClosedR, eyeTracking && !sleepy && activeMotion == null && !isDocked);
        }
        if (tlBlend > 0.01f) {
            drawSideHead(canvas, tlBlend, turnLeft, false, drawOriginX, drawOriginY, fitScale,
                    totalAngleDeg, breath, m, isClosedR, eyeTracking && !sleepy && activeMotion == null && !isDocked);
        }

        // 9. Draw Cookie Prop (for eat motion)
        if (m.hasCookie && m.cookieAlpha > 0.01f) {
            drawCookieProp(canvas, drawOriginX, drawOriginY, fitScale, m);
        }

        // 10. Draw Expression Particles
        if (expressionOverlay && !particles.isEmpty()) {
            drawParticles(canvas, drawOriginX, drawOriginY, fitScale);
        }

        // 11. Populate hit bounds for PetView touch & window mask
        if (hitBounds != null) {
            float halfW = (canvasW * 0.44f) * fitScale;
            float halfH = (canvasH * 0.42f) * fitScale;
            hitBounds.set(
                    clamp(drawOriginX - halfW, 0f, viewW),
                    clamp(drawOriginY - halfH, 0f, viewH),
                    clamp(drawOriginX + halfW, 0f, viewW),
                    clamp(drawOriginY + halfH, 0f, viewH)
            );
            if (isDocked) {
                hitBounds.set(0f, 0f, viewW, viewH);
            }
        }
    }

    private float[] computeEdgeOrigin(int side, float depthModelPx, float angDeg, float fitScale, int viewW, int viewH) {
        float faceCx = side == 0 ? 878.5f : 509.0f;
        float faceCy = side == 0 ? 771.5f : 774.0f;
        float exEye = faceCx - canvasW * 0.5f;
        float eyEye = faceCy - canvasH * 0.62f;
        double rad = Math.toRadians(angDeg);
        float cA = (float) Math.cos(rad), sA = (float) Math.sin(rad);
        float rotX = exEye * cA - eyEye * sA;
        float rotY = exEye * sA + eyEye * cA + canvasH * 0.12f;
        float targetEyeX = side == 0 ? (depthModelPx * fitScale) : (viewW - depthModelPx * fitScale);
        float targetEyeY = viewH * 0.50f;
        return new float[]{targetEyeX - rotX * fitScale, targetEyeY - rotY * fitScale};
    }

    private void drawFrontHead(Canvas canvas, float alpha, float ox, float oy, float fitScale,
                               float totalAngleDeg, float breath, MotionOut m,
                               float openR, float openL, boolean isClosedR, boolean isClosedL,
                               float lipOpen, boolean expressionOverlay) {
        float gazeShiftX = currEyeX * 24f;
        float gazeShiftY = currEyeY * 16f;
        float px = currHeadX * 32f;
        float py = currHeadY * 18f;
        float eyePerspR = 1f + currHeadX * 0.04f;
        float eyePerspL = 1f - currHeadX * 0.10f;

        bmpPaint.setAlpha(Math.round(alpha * 255f));
        for (int i = 0; i < layers.size(); i++) {
            Layer l = layers.get(i);
            if (l.bmp == null) continue;
            String id = l.id;

            // Hide blue iris & white sclera completely when closed -> pure-black blinking!
            if (("04_eye_white_R".equals(id) || "05_eye_iris_R".equals(id)) && isClosedR) continue;
            if (("07_eye_white_L".equals(id) || "08_eye_iris_L".equals(id)) && isClosedL) continue;

            int save = canvas.save();
            canvas.translate(ox, oy);
            canvas.scale(fitScale * (1f + m.squashX), fitScale * (1f + m.squashY));
            canvas.translate(0f, canvasH * 0.12f);
            canvas.rotate(totalAngleDeg);
            canvas.translate(-canvasW * 0.5f, -canvasH * 0.62f + breath * 4f);

            // 2.5D depth parallax
            if ("01_back_hair".equals(id)) {
                canvas.translate(-px * 0.65f, -py * 0.45f);
            } else if ("02_face_base".equals(id)) {
                canvas.translate(px * 0.15f, py * 0.15f);
            } else if ("03_mouth".equals(id)) {
                canvas.translate(px * 0.45f, py * 0.40f);
            } else if (id.startsWith("04_") || id.startsWith("05_") || id.startsWith("06_")
                    || id.startsWith("07_") || id.startsWith("08_") || id.startsWith("09_")) {
                canvas.translate(px * 0.48f, py * 0.42f);
            } else if ("10_eyebrows".equals(id)) {
                canvas.translate(px * 0.52f, py * 0.48f + m.browY);
            } else if ("11_front_hair".equals(id)) {
                canvas.translate(px * 0.30f, py * 0.25f);
            } else if ("12_bow".equals(id)) {
                canvas.translate(px * 0.35f, py * 0.22f);
                canvas.rotate(bowPos * 0.42f, l.pivotX, l.pivotY);
            } else if ("13_wheat_clip".equals(id)) {
                canvas.translate(px * 0.35f, py * 0.22f);
                canvas.rotate(wheatPos * 0.40f, l.pivotX, l.pivotY);
            }

            // Skip default eyebrow layer when custom expressive brows are active (drawn over bangs below)
            if ("10_eyebrows".equals(id) && m.browMode != 0) {
                canvas.restoreToCount(save);
                continue;
            }

            // Half-closed upper eyelid clipping (reveals exact shaded skin of 02_face_base above eyelid!)
            boolean halfR = !isClosedR && openR < 0.96f;
            boolean halfL = !isClosedL && openL < 0.96f;
            float lidYR = 696f + (1f - openR) * 132f;
            float lidYL = 696f + (1f - openL) * 136f;
            float tiltR = m.lidTilt * Math.min(1f, (1f - openR) * 2.5f);
            float tiltL = m.lidTilt * Math.min(1f, (1f - openL) * 2.5f);

            if (halfR && ("04_eye_white_R".equals(id) || "05_eye_iris_R".equals(id) || "06_eyelash_R".equals(id))) {
                clipPath.reset();
                clipPath.moveTo(280f, lidYR - tiltR);
                clipPath.lineTo(560f, lidYR + tiltR);
                clipPath.lineTo(560f, 920f);
                clipPath.lineTo(280f, 920f);
                clipPath.close();
                canvas.clipPath(clipPath);
            } else if (halfL && ("07_eye_white_L".equals(id) || "08_eye_iris_L".equals(id) || "09_eyelash_L".equals(id))) {
                clipPath.reset();
                clipPath.moveTo(650f, lidYL + tiltL);
                clipPath.lineTo(940f, lidYL - tiltL);
                clipPath.lineTo(940f, 920f);
                clipPath.lineTo(650f, 920f);
                clipPath.close();
                canvas.clipPath(clipPath);
            }

            // Right eye (viewer's left) iris & lashes
            if ("05_eye_iris_R".equals(id)) {
                canvas.translate(440f, 775f);
                canvas.scale(eyePerspR, 1f);
                canvas.translate(-440f + gazeShiftX, -775f + gazeShiftY);
            } else if ("08_eye_iris_L".equals(id)) {
                canvas.translate(774f, 778f);
                canvas.scale(eyePerspL, 1f);
                canvas.translate(-774f + gazeShiftX, -778f + gazeShiftY);
            } else if ("06_eyelash_R".equals(id) && isClosedR) {
                if (m.flatEyes > 0.45f) drawHappyFlatEye(canvas, 440f, 782f, 68f, false, alpha);
                else drawBlackClosedEye(canvas, 440f, 784f, 68f, false, alpha);
                canvas.restoreToCount(save);
                continue;
            } else if ("09_eyelash_L".equals(id) && isClosedL) {
                if (m.flatEyes > 0.45f) drawHappyFlatEye(canvas, 774f, 785f, 68f, true, alpha);
                else drawBlackClosedEye(canvas, 774f, 787f, 68f, true, alpha);
                canvas.restoreToCount(save);
                continue;
            } else if ("03_mouth".equals(id) && lipOpen > 0.08f) {
                drawOpenMouth(canvas, 595f, 892f, lipOpen, alpha);
                canvas.restoreToCount(save);
                continue;
            }

            dstRect.set(l.x, l.y, l.x + l.w, l.y + l.h);
            canvas.drawBitmap(l.bmp, null, dstRect, bmpPaint);

            // Draw crisp upper eyelid lash line & crease outside clip when half-closed
            if ("06_eyelash_R".equals(id) && halfR) {
                canvas.restoreToCount(save);
                save = canvas.save();
                canvas.translate(ox, oy);
                canvas.scale(fitScale * (1f + m.squashX), fitScale * (1f + m.squashY));
                canvas.translate(0f, canvasH * 0.12f);
                canvas.rotate(totalAngleDeg);
                canvas.translate(-canvasW * 0.5f + px * 0.48f, -canvasH * 0.62f + breath * 4f + py * 0.42f);
                drawHalfClosedEyelid(canvas, lidYR, tiltR, false, alpha);
            } else if ("09_eyelash_L".equals(id) && halfL) {
                canvas.restoreToCount(save);
                save = canvas.save();
                canvas.translate(ox, oy);
                canvas.scale(fitScale * (1f + m.squashX), fitScale * (1f + m.squashY));
                canvas.translate(0f, canvasH * 0.12f);
                canvas.rotate(totalAngleDeg);
                canvas.translate(-canvasW * 0.5f + px * 0.48f, -canvasH * 0.62f + breath * 4f + py * 0.42f);
                drawHalfClosedEyelid(canvas, lidYL, tiltL, true, alpha);
            }

            // Extra happy/shy soft layered blush boost on face_base
            if ("02_face_base".equals(id) && m.blushBoost > 0.02f && expressionOverlay) {
                drawPaint.setStyle(Paint.Style.FILL);
                int aOuter = Math.min(72, Math.round(m.blushBoost * 56f * alpha));
                int aInner = Math.min(88, Math.round(m.blushBoost * 68f * alpha));
                drawPaint.setColor(Color.argb(aOuter, 255, 138, 142));
                tmpRect.set(288f, 818f, 456f, 908f);
                canvas.drawOval(tmpRect, drawPaint);
                tmpRect.set(754f, 818f, 922f, 908f);
                canvas.drawOval(tmpRect, drawPaint);
                drawPaint.setColor(Color.argb(aInner, 255, 118, 126));
                tmpRect.set(318f, 835f, 428f, 892f);
                canvas.drawOval(tmpRect, drawPaint);
                tmpRect.set(782f, 835f, 892f, 892f);
                canvas.drawOval(tmpRect, drawPaint);
            }
            // Draw custom expressive eyebrows cleanly over bangs (anime peek-through style)
            if ("11_front_hair".equals(id) && m.browMode != 0) {
                canvas.translate(px * 0.22f, py * 0.23f + m.browY);
                drawCustomEyebrows(canvas, m.browMode, alpha * 0.92f);
            }

            canvas.restoreToCount(save);
        }
        bmpPaint.setAlpha(255);
    }

    private void drawSideHead(Canvas canvas, float blend, SideHead sh, boolean isRightSide,
                              float ox, float oy, float fitScale, float totalAngleDeg,
                              float breath, MotionOut m, boolean isClosed, boolean sideFollow) {
        if (!sh.ready()) return;
        int save = canvas.save();
        bmpPaint.setAlpha(Math.round(blend * 255f));
        float followX = sideFollow ? currEyeX * 15f * fitScale : 0f;
        float followY = sideFollow ? currEyeY * 10f * fitScale : 0f;
        float followTilt = sideFollow ? currEyeX * 2.4f : 0f;

        canvas.translate(ox + followX, oy + followY);
        canvas.scale(fitScale * (1f + m.squashX), fitScale * (1f + m.squashY));
        canvas.translate(0f, canvasH * 0.12f);
        canvas.rotate(totalAngleDeg + followTilt);
        canvas.translate(-canvasW * 0.5f, -canvasH * 0.62f + breath * 4f);

        dstRect.set(sh.x, sh.y, sh.x + sh.w, sh.y + sh.h);
        Bitmap activeBase = (isClosed && sh.closedBmp != null) ? sh.closedBmp : sh.baseBmp;
        canvas.drawBitmap(activeBase, null, dstRect, bmpPaint);

        if (isClosed && sh.eyes.size() >= 2) {
            EyeBox e0 = sh.eyes.get(0);
            EyeBox e1 = sh.eyes.get(1);
            if (sh.closedBmp == null) {
                drawPaint.setStyle(Paint.Style.FILL);
                drawPaint.setColor(Color.argb(Math.round(blend * 255f), 252, 231, 218));
                tmpRect.set(e0.x - 6f - e0.w * 0.74f, e0.y - 4f - e0.h * 0.62f,
                        e0.x - 6f + e0.w * 0.74f, e0.y - 4f + e0.h * 0.62f);
                canvas.drawOval(tmpRect, drawPaint);
                tmpRect.set(e1.x + 2f - e1.w * 0.74f, e1.y - 4f - e1.h * 0.62f,
                        e1.x + 2f + e1.w * 0.74f, e1.y - 4f + e1.h * 0.62f);
                canvas.drawOval(tmpRect, drawPaint);
            }
            if (isRightSide) {
                drawBlackClosedEye(canvas, e0.x - 8f, e0.y + 4f, 62f, false, blend);
                drawBlackClosedEye(canvas, e1.x - 4f, e1.y + 4f, 42f, true, blend);
            } else {
                drawBlackClosedEye(canvas, e0.x + 4f, e0.y + 4f, 42f, false, blend);
                drawBlackClosedEye(canvas, e1.x + 6f, e1.y + 4f, 62f, true, blend);
            }
        } else {
            // 3-layer Live2D gaze stack: sclera base -> clipped shifting irises -> clean eyelashes/bangs on top
            float sideGazeX = currEyeX * 20f;
            float sideGazeY = currEyeY * 14f;
            int irisSave = canvas.save();
            if (sh.scleraBoxes.size() >= 2) {
                clipPath.reset();
                for (int i = 0; i < sh.scleraBoxes.size(); i++) {
                    ScleraBox sb = sh.scleraBoxes.get(i);
                    float rx = sb.rx * 1.06f, ry = sb.ry * 1.06f;
                    tmpRect.set(sb.cx - rx, sb.cy - ry, sb.cx + rx, sb.cy + ry);
                    clipPath.addOval(tmpRect, Path.Direction.CW);
                }
                canvas.clipPath(clipPath);
            }
            dstRect.set(sh.x + sideGazeX, sh.y + sideGazeY, sh.x + sh.w + sideGazeX, sh.y + sh.h + sideGazeY);
            canvas.drawBitmap(sh.irisBmp, null, dstRect, bmpPaint);
            canvas.restoreToCount(irisSave);

            dstRect.set(sh.x, sh.y, sh.x + sh.w, sh.y + sh.h);
            canvas.drawBitmap(sh.lashBmp, null, dstRect, bmpPaint);
        }

        bmpPaint.setAlpha(255);
        canvas.restoreToCount(save);
    }

    /** Crisp half-closed upper eyelid lash line + outer wing + soft eyelid crease. */
    private void drawHalfClosedEyelid(Canvas canvas, float lidY, float tilt, boolean isLeftEye, float alpha) {
        int a = Math.round(alpha * 255f);
        drawPaint.setStyle(Paint.Style.STROKE);
        drawPaint.setStrokeCap(Paint.Cap.ROUND);
        drawPaint.setStrokeJoin(Paint.Join.ROUND);

        float xStart = isLeftEye ? 694f : 334f;
        float xEnd   = isLeftEye ? 890f : 514f;
        float yStart = isLeftEye ? (lidY + tilt) : (lidY - tilt);
        float yEnd   = isLeftEye ? (lidY - tilt) : (lidY + tilt);

        // Main dark-brown upper lash line
        drawPaint.setColor(Color.argb(a, 50, 32, 26));
        drawPaint.setStrokeWidth(12.5f);
        canvas.drawLine(xStart, yStart, xEnd, yEnd, drawPaint);

        // Outer eyelash flick
        drawPaint.setStrokeWidth(7.5f);
        if (!isLeftEye) {
            canvas.drawLine(xStart, yStart, xStart - 16f, yStart - 10f, drawPaint);
        } else {
            canvas.drawLine(xEnd, yEnd, xEnd + 16f, yEnd - 10f, drawPaint);
        }

        // Soft upper eyelid crease above the lowered lid
        drawPaint.setColor(Color.argb(Math.round(alpha * 125f), 125, 86, 72));
        drawPaint.setStrokeWidth(3.8f);
        float cStart = isLeftEye ? 724f : 368f;
        float cEnd   = isLeftEye ? 848f : 484f;
        canvas.drawLine(cStart, lidY - 23f, cEnd, lidY - 23f, drawPaint);
    }

    /** Pure-black blink / sleepy closed eye with zero blue bleed. */
    private void drawBlackClosedEye(Canvas canvas, float cx, float cy, float halfW, boolean isLeftEye, float alpha) {
        int a = Math.round(alpha * 255f);
        drawPaint.setStyle(Paint.Style.STROKE);
        drawPaint.setStrokeCap(Paint.Cap.ROUND);
        drawPaint.setStrokeJoin(Paint.Join.ROUND);

        // Main pure-black curved lash line
        drawPaint.setColor(Color.argb(a, 24, 18, 16));
        drawPaint.setStrokeWidth(11.5f);
        eyePath.reset();
        eyePath.moveTo(cx - halfW, cy - 2f);
        eyePath.quadTo(cx, cy + 16f, cx + halfW, cy - 2f);
        canvas.drawPath(eyePath, drawPaint);

        // Outer eyelash flick
        drawPaint.setStrokeWidth(7.5f);
        float outX = isLeftEye ? cx + halfW : cx - halfW;
        float dir = isLeftEye ? 1f : -1f;
        canvas.drawLine(outX, cy - 2f, outX + dir * 13f, cy - 11f, drawPaint);

        // Soft upper eyelid crease
        drawPaint.setColor(Color.argb(Math.round(alpha * 115f), 110, 74, 62));
        drawPaint.setStrokeWidth(3.5f);
        eyePath.reset();
        eyePath.moveTo(cx - halfW * 0.62f, cy - 24f);
        eyePath.quadTo(cx, cy - 34f, cx + halfW * 0.62f, cy - 24f);
        canvas.drawPath(eyePath, drawPaint);
    }

    /** Detailed flat-line happy closed eye with gently upturned outer corners and eyelid creases. */
    private void drawHappyFlatEye(Canvas canvas, float cx, float cy, float halfW, boolean isLeftEye, float alpha) {
        int a = Math.round(alpha * 255f);
        drawPaint.setStyle(Paint.Style.STROKE);
        drawPaint.setStrokeCap(Paint.Cap.ROUND);
        drawPaint.setStrokeJoin(Paint.Join.ROUND);

        // Main warm dark-brown horizontal smiling line with upturned outer corner
        drawPaint.setColor(Color.argb(a, 62, 42, 34));
        drawPaint.setStrokeWidth(11f);
        eyePath.reset();
        if (!isLeftEye) {
            eyePath.moveTo(cx - halfW - 6f, cy - 10f);
            eyePath.quadTo(cx - halfW * 0.45f, cy + 4f, cx + halfW * 0.85f, cy + 2f);
        } else {
            eyePath.moveTo(cx - halfW * 0.85f, cy + 2f);
            eyePath.quadTo(cx + halfW * 0.45f, cy + 4f, cx + halfW + 6f, cy - 10f);
        }
        canvas.drawPath(eyePath, drawPaint);

        // Secondary delicate lash flicks
        drawPaint.setStrokeWidth(6f);
        float outX = isLeftEye ? cx + halfW + 2f : cx - halfW - 2f;
        float dir = isLeftEye ? 1f : -1f;
        canvas.drawLine(outX, cy - 8f, outX + dir * 12f, cy - 19f, drawPaint);

        // Upper eyelid crease
        drawPaint.setColor(Color.argb(Math.round(alpha * 135f), 125, 84, 68));
        drawPaint.setStrokeWidth(3.8f);
        eyePath.reset();
        eyePath.moveTo(cx - halfW * 0.58f, cy - 22f);
        eyePath.quadTo(cx, cy - 32f, cx + halfW * 0.58f, cy - 22f);
        canvas.drawPath(eyePath, drawPaint);
    }

    private void drawCustomEyebrows(Canvas canvas, int mode, float alpha) {
        drawPaint.setStyle(Paint.Style.STROKE);
        drawPaint.setStrokeCap(Paint.Cap.ROUND);
        drawPaint.setColor(Color.argb(Math.round(alpha * 240f), 84, 58, 46));
        drawPaint.setStrokeWidth(9f);
        if (mode == 1) { // impatient furrow
            canvas.drawLine(375f, 648f, 505f, 668f, drawPaint);
            canvas.drawLine(840f, 648f, 710f, 668f, drawPaint);
        } else if (mode == 2) { // angry V-brows
            canvas.drawLine(368f, 636f, 512f, 684f, drawPaint);
            canvas.drawLine(846f, 636f, 702f, 684f, drawPaint);
        } else if (mode == 3) { // disgust asymmetric
            canvas.drawLine(372f, 660f, 504f, 654f, drawPaint);
            canvas.drawLine(710f, 656f, 842f, 640f, drawPaint);
        }
    }

    private void drawOpenMouth(Canvas canvas, float cx, float cy, float open, float alpha) {
        int a = Math.round(alpha * 255f);
        float rx = 18f + open * 15f;
        float ry = 8f + open * 22f;
        drawPaint.setStyle(Paint.Style.FILL);
        drawPaint.setColor(Color.argb(a, 188, 92, 92));
        tmpRect.set(cx - rx, cy - ry * 0.45f, cx + rx, cy + ry);
        canvas.drawOval(tmpRect, drawPaint);
        // Cute inner tongue highlight
        drawPaint.setColor(Color.argb(a, 242, 148, 148));
        tmpRect.set(cx - rx * 0.65f, cy + ry * 0.12f, cx + rx * 0.65f, cy + ry * 0.92f);
        canvas.drawOval(tmpRect, drawPaint);
        // Outline
        drawPaint.setStyle(Paint.Style.STROKE);
        drawPaint.setStrokeWidth(4.5f);
        drawPaint.setColor(Color.argb(a, 108, 66, 56));
        tmpRect.set(cx - rx, cy - ry * 0.45f, cx + rx, cy + ry);
        canvas.drawOval(tmpRect, drawPaint);
    }

    private void drawCookieProp(Canvas canvas, float cx, float cy, float fitScale, MotionOut m) {
        int save = canvas.save();
        float x = cx + m.cookieX * fitScale;
        float y = cy + m.cookieY * fitScale;
        float r = 46f * m.cookieScale * fitScale;
        int a = Math.round(clamp(m.cookieAlpha, 0f, 1f) * 255f);
        canvas.translate(x, y);
        drawPaint.setStyle(Paint.Style.FILL);
        drawPaint.setColor(Color.argb(a, 218, 165, 98));
        canvas.drawCircle(0f, 0f, r, drawPaint);
        drawPaint.setStyle(Paint.Style.STROKE);
        drawPaint.setStrokeWidth(3.5f * fitScale);
        drawPaint.setColor(Color.argb(a, 146, 98, 52));
        canvas.drawCircle(0f, 0f, r, drawPaint);
        // Chocolate chips
        drawPaint.setStyle(Paint.Style.FILL);
        drawPaint.setColor(Color.argb(a, 92, 54, 34));
        canvas.drawCircle(-r * 0.35f, -r * 0.25f, r * 0.14f, drawPaint);
        canvas.drawCircle(r * 0.28f, -r * 0.18f, r * 0.12f, drawPaint);
        canvas.drawCircle(-r * 0.12f, r * 0.30f, r * 0.13f, drawPaint);
        canvas.drawCircle(r * 0.32f, r * 0.26f, r * 0.11f, drawPaint);
        canvas.restoreToCount(save);
    }

    private void drawParticles(Canvas canvas, float ox, float oy, float fitScale) {
        for (int i = 0; i < particles.size(); i++) {
            Particle p = particles.get(i);
            float u = p.life / p.maxLife;
            float alpha = u < 0.2f ? (u / 0.2f) : (1f - (u - 0.2f) / 0.8f);
            int a = Math.round(clamp(alpha, 0f, 1f) * 240f);
            float px = ox + p.x * fitScale;
            float py = oy + p.y * fitScale;
            float sz = p.size * fitScale;
            if (p.type == 4) { // cookie crumb
                drawPaint.setStyle(Paint.Style.FILL);
                drawPaint.setColor(Color.argb(a, 198, 140, 74));
                canvas.drawCircle(px, py, Math.max(2f, sz * 0.6f), drawPaint);
            } else {
                textPaint.setTextSize(Math.max(24f, sz * 1.15f));
                if (p.type == 1) {
                    textPaint.setColor(Color.argb(a, 245, 110, 140));
                    canvas.drawText("♥", px, py, textPaint);
                } else if (p.type == 2) {
                    textPaint.setColor(Color.argb(a, 232, 74, 74));
                    canvas.drawText("💢", px, py, textPaint);
                } else if (p.type == 3) {
                    textPaint.setColor(Color.argb(a, 108, 172, 232));
                    canvas.drawText("💧", px, py, textPaint);
                } else if (p.type == 5) {
                    textPaint.setColor(Color.argb(a, 134, 152, 206));
                    canvas.drawText("Z", px, py, textPaint);
                } else {
                    textPaint.setColor(Color.argb(a, 245, 196, 78));
                    canvas.drawText("✦", px, py, textPaint);
                }
            }
        }
    }

    private void evaluateMotion(long now, boolean expressionOverlay) {
        MotionOut out = motionOut;
        out.headX = 0f; out.headY = 0f; out.angleZ = 0f;
        out.offsetX = 0f; out.offsetY = 0f; out.squashX = 0f; out.squashY = 0f;
        out.eyeOpenR = 1f; out.eyeOpenL = 1f; out.lidTilt = 0f; out.eyeShiftX = 0f; out.eyeShiftY = 0f;
        out.flatEyes = 0f; out.blushBoost = 0f; out.mouthOpen = 0f; out.browY = 0f;
        out.turnRightBlend = 0f; out.turnLeftBlend = 0f;
        out.browMode = 0; out.hasCookie = false; out.popOutSide = -1;
        out.popOutProgress = 0f; out.popOutWindup = 0f; out.popOutArcY = 0f;

        if (activeMotion == null) return;
        float p = (now - motionStartMs) / (float) Math.max(1L, motionDurationMs);
        if (p >= 1f) {
            activeMotion = null;
            return;
        }
        float env = (float) Math.sin(p * Math.PI);

        switch (activeMotion) {
            case MOTION_HAPPY:
                out.flatEyes = env > 0.18f ? 1f : 0f;
                out.blushBoost = env;
                out.angleZ = (float) Math.sin(p * Math.PI * 3.0) * 6.5f * env;
                out.offsetY = -Math.abs((float) Math.sin(p * Math.PI * 2.0)) * 28f;
                out.squashX = 0.04f * env;
                out.squashY = -0.03f * env;
                break;

            case MOTION_IMPATIENT: {
                float hold = Math.min(1f, env * 1.45f);
                out.browMode = 1;
                out.eyeOpenR = 1f - 0.54f * hold;
                out.eyeOpenL = 1f - 0.54f * hold;
                out.lidTilt = 0f;
                out.angleZ = (float) Math.sin(p * Math.PI * 6.0) * 5.5f * env;
                out.eyeShiftX = (float) Math.sin(p * Math.PI * 2.0) * 0.82f;
                out.eyeShiftY = -0.22f * env;
                out.mouthOpen = 0.16f * env;
                out.offsetY = -Math.abs((float) Math.sin(p * Math.PI * 4.0)) * 14f;
                break;
            }

            case MOTION_ANGRY: {
                float hold = Math.min(1f, env * 1.45f);
                out.browMode = 2;
                out.eyeOpenR = 1f - 0.34f * hold;
                out.eyeOpenL = 1f - 0.34f * hold;
                out.lidTilt = 12f * hold;
                out.blushBoost = env * 0.90f;
                out.angleZ = (float) Math.sin(p * Math.PI * 10.0) * 7.5f * env;
                out.offsetX = (float) Math.sin(p * Math.PI * 12.0) * 14f * env;
                out.squashX = 0.05f * env;
                out.squashY = -0.04f * env;
                out.mouthOpen = 0.42f * env;
                break;
            }

            case MOTION_DISGUST: {
                float hold = Math.min(1f, env * 1.45f);
                out.browMode = 3;
                out.eyeOpenR = 1f - 0.58f * hold;
                out.eyeOpenL = 1f - 0.58f * hold;
                out.lidTilt = -5f * hold;
                out.eyeShiftX = -0.78f * env;
                out.eyeShiftY = -0.22f * env;
                out.angleZ = 8.5f * env;
                out.offsetX = 18f * env;
                break;
            }

            case MOTION_WINK:
                out.eyeOpenR = (p > 0.12f && p < 0.84f) ? 0f : 1f;
                out.eyeOpenL = 1f - 0.18f * env;
                out.blushBoost = 0.55f * env;
                out.angleZ = 8.5f * env;
                out.headX = 0.38f * env;
                out.browY = -10f * env;
                out.mouthOpen = 0.32f * env;
                break;

            case MOTION_NOD: {
                float nWave = (float) Math.sin(p * Math.PI * 4.0);
                float down = Math.max(0f, nWave);
                out.headY = down * 0.95f;
                out.offsetY = down * 36f;
                out.squashY = -down * 0.035f;
                out.squashX = down * 0.025f;
                out.mouthOpen = 0.18f * env;
                break;
            }

            case MOTION_SHAKE: {
                float sWave = (float) Math.sin(p * Math.PI * 5.0) * env;
                out.headX = sWave * 1.15f;
                out.angleZ = -sWave * 6.5f;
                out.eyeShiftX = -sWave * 0.45f;
                out.browY = 4f * env;
                break;
            }

            case MOTION_SURPRISED: {
                float hop = (float) Math.sin(Math.min(1f, p * 2.4f) * Math.PI);
                out.offsetY = -hop * 55f;
                out.squashY = hop * 0.075f - (1f - hop) * 0.02f * env;
                out.squashX = -hop * 0.05f + (1f - hop) * 0.02f * env;
                out.browY = -22f * env;
                out.mouthOpen = 0.90f * env;
                break;
            }

            case MOTION_SHY: {
                float hold = Math.min(1f, env * 1.35f);
                out.eyeOpenR = 1f - 0.38f * hold;
                out.eyeOpenL = 1f - 0.38f * hold;
                out.lidTilt = -4f * hold;
                out.blushBoost = 1.25f * env;
                out.angleZ = -8.5f * env + (float) Math.sin(p * Math.PI * 3.5) * 1.8f * env;
                out.headY = 0.45f * env;
                out.headX = -0.35f * env;
                out.eyeShiftX = (float) Math.sin(p * Math.PI * 2.6) * 0.65f * env;
                out.eyeShiftY = 0.22f * env;
                out.browY = 7f * env;
                break;
            }

            case MOTION_SLEEPY: {
                if (p < 0.78f) {
                    float dp = p / 0.78f;
                    float droop = (float) Math.sin(dp * Math.PI * 0.5);
                    out.eyeOpenR = 1f - droop;
                    out.eyeOpenL = 1f - droop;
                    out.lidTilt = -7f * droop;
                    out.headY = droop * 0.85f;
                    out.offsetY = droop * 28f;
                    out.browY = droop * 9f;
                } else {
                    float wp = (p - 0.78f) / 0.22f;
                    float jerk = (float) Math.sin(wp * Math.PI);
                    out.offsetY = -jerk * 34f;
                    out.angleZ = -jerk * 5f;
                    out.squashY = jerk * 0.05f;
                    out.squashX = -jerk * 0.03f;
                    out.browY = -jerk * 16f;
                }
                break;
            }

            case MOTION_EAT: {
                final float mouthX = -80f;
                final float mouthY = 308f;
                if (p < 0.34f) {
                    out.hasCookie = true;
                    float u = p / 0.34f;
                    float ease = u * u * (3f - 2f * u);
                    out.cookieX = 160f * (1f - ease) + mouthX * ease;
                    out.cookieY = 175f * (1f - ease) + mouthY * ease - (float) Math.sin(u * Math.PI) * 55f;
                    out.cookieScale = 0.72f + 0.32f * Math.min(1f, u * 1.6f);
                    out.cookieAlpha = Math.min(1f, u * 2.6f);
                    out.eyeShiftX = clamp((out.cookieX + 68f) / 240f, -0.85f, 0.85f);
                    out.eyeShiftY = clamp((out.cookieY - 194f) / 240f, -0.75f, 0.90f);
                    out.mouthOpen = Math.max(0f, (u - 0.45f) / 0.55f) * 0.95f;
                } else if (p < 0.44f) {
                    out.hasCookie = true;
                    float u = (p - 0.34f) / 0.10f;
                    out.cookieX = mouthX;
                    out.cookieY = mouthY;
                    out.cookieScale = 1.0f * (1f - u);
                    out.cookieAlpha = 1f - u;
                    out.eyeShiftX = 0f;
                    out.eyeShiftY = 0.45f * (1f - u);
                    out.mouthOpen = 0.95f * (1f - u);
                    out.squashX = 0.06f * (float) Math.sin(u * Math.PI);
                    out.squashY = -0.05f * (float) Math.sin(u * Math.PI);
                    if (expressionOverlay && eatCrumbsStage == 0) {
                        eatCrumbsStage = 1;
                        spawnParticles(4, 7, mouthX, mouthY);
                        spawnParticles(1, 3, mouthX, -140f);
                    }
                } else if (p < 0.80f) {
                    float u = (p - 0.44f) / 0.36f;
                    float chew = (float) Math.sin(u * Math.PI * 5.0);
                    out.mouthOpen = Math.abs(chew) * 0.46f;
                    out.squashX = chew * 0.035f;
                    out.squashY = -chew * 0.035f;
                    out.blushBoost = 0.65f;
                    out.angleZ = (float) Math.sin(u * Math.PI * 2.5) * 4.5f;
                } else {
                    float u = (p - 0.80f) / 0.20f;
                    out.flatEyes = 1f;
                    out.blushBoost = 0.90f;
                    out.angleZ = (float) Math.sin(u * Math.PI * 2.0) * 5.5f;
                }
                break;
            }

            case MOTION_JUMP_LEFT:
            case MOTION_JUMP_RIGHT: {
                boolean isRight = MOTION_JUMP_RIGHT.equals(activeMotion);
                if (isRight) out.turnRightBlend = 1f;
                else out.turnLeftBlend = 1f;
                if (p < 0.20f) {
                    float u = p / 0.20f;
                    out.squashX = 0.10f * u;
                    out.squashY = -0.10f * u;
                    out.offsetY = 26f * u;
                } else if (p < 0.78f) {
                    float u = (p - 0.20f) / 0.58f;
                    float arc = (float) Math.sin(u * Math.PI);
                    out.offsetY = -95f * arc;
                    out.squashX = -0.06f * arc;
                    out.squashY = 0.08f * arc;
                    out.angleZ = (isRight ? -8f : 8f) * arc;
                } else {
                    float u = (p - 0.78f) / 0.22f;
                    float land = (float) Math.sin(u * Math.PI);
                    out.squashX = 0.09f * land;
                    out.squashY = -0.08f * land;
                    out.offsetY = 18f * land;
                }
                break;
            }

            case MOTION_JUMP_UP_LEFT:
            case MOTION_JUMP_UP_RIGHT: {
                boolean isRight = MOTION_JUMP_UP_RIGHT.equals(activeMotion);
                if (isRight) out.turnRightBlend = 1f;
                else out.turnLeftBlend = 1f;
                if (p < 0.24f) {
                    float u = p / 0.24f;
                    out.squashX = 0.16f * u;
                    out.squashY = -0.18f * u;
                    out.offsetY = 48f * u;
                } else if (p < 0.74f) {
                    float u = (p - 0.24f) / 0.50f;
                    float arc = (float) Math.sin(u * Math.PI);
                    out.offsetY = -45f * arc;
                    out.squashX = -0.11f * arc;
                    out.squashY = 0.15f * arc;
                    out.angleZ = (isRight ? -9f : 9f) * arc;
                    out.eyeShiftY = -0.65f * arc;
                } else {
                    float u = (p - 0.74f) / 0.26f;
                    float land = (float) Math.sin(u * Math.PI);
                    out.squashX = 0.14f * land;
                    out.squashY = -0.13f * land;
                    out.offsetY = 26f * land;
                }
                break;
            }

            case MOTION_JUMP_DOWN_LEFT:
            case MOTION_JUMP_DOWN_RIGHT: {
                boolean isRight = MOTION_JUMP_DOWN_RIGHT.equals(activeMotion);
                if (isRight) out.turnRightBlend = 1f;
                else out.turnLeftBlend = 1f;
                if (p < 0.22f) {
                    float u = p / 0.22f;
                    float hop = (float) Math.sin(u * Math.PI);
                    out.offsetY = -36f * hop;
                    out.squashX = -0.09f * hop;
                    out.squashY = 0.11f * hop;
                    out.angleZ = (isRight ? -7f : 7f) * hop;
                } else if (p < 0.70f) {
                    float u = (p - 0.22f) / 0.48f;
                    float fall = (float) Math.sin(u * Math.PI);
                    out.squashX = -0.07f * fall;
                    out.squashY = 0.10f * fall;
                    out.eyeShiftY = 0.65f * fall;
                } else {
                    float u = (p - 0.70f) / 0.30f;
                    float land = (float) Math.sin(u * Math.PI);
                    out.squashX = 0.17f * land;
                    out.squashY = -0.15f * land;
                    out.offsetY = 34f * land;
                }
                break;
            }

            case MOTION_POP_OUT_LEFT:
            case MOTION_POP_OUT_RIGHT: {
                boolean isLeft = MOTION_POP_OUT_LEFT.equals(activeMotion);
                out.popOutSide = isLeft ? 0 : 1;
                if (isLeft) out.turnRightBlend = 1f;
                else out.turnLeftBlend = 1f;
                if (p < 0.18f) {
                    float u = p / 0.18f;
                    out.popOutWindup = -34f * u;
                    out.squashX = 0.08f * u;
                    out.squashY = -0.08f * u;
                } else if (p < 0.80f) {
                    float u = (p - 0.18f) / 0.62f;
                    float ease = 1f - (float) Math.pow(1f - u, 3.0);
                    out.popOutProgress = ease;
                    out.popOutArcY = -(float) Math.sin(u * Math.PI) * 120f;
                    out.squashX = -0.05f * (float) Math.sin(u * Math.PI);
                    out.squashY = 0.06f * (float) Math.sin(u * Math.PI);
                } else {
                    float u = (p - 0.80f) / 0.20f;
                    float land = (float) Math.sin(u * Math.PI);
                    out.popOutProgress = 1f;
                    out.squashX = 0.09f * land;
                    out.squashY = -0.08f * land;
                }
                break;
            }
            default:
                break;
        }
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    void release() {
        for (Layer l : layers) {
            if (l.bmp != null && !l.bmp.isRecycled()) l.bmp.recycle();
            l.bmp = null;
        }
        layers.clear();
        releaseSideHead(turnRight);
        releaseSideHead(turnLeft);
        loaded = false;
        loadFailed = false;
    }

    private static void releaseSideHead(SideHead sh) {
        if (sh == null) return;
        if (sh.baseBmp != null && !sh.baseBmp.isRecycled()) sh.baseBmp.recycle();
        if (sh.closedBmp != null && !sh.closedBmp.isRecycled()) sh.closedBmp.recycle();
        if (sh.irisBmp != null && !sh.irisBmp.isRecycled()) sh.irisBmp.recycle();
        if (sh.lashBmp != null && !sh.lashBmp.isRecycled()) sh.lashBmp.recycle();
        sh.baseBmp = null;
        sh.closedBmp = null;
        sh.irisBmp = null;
        sh.lashBmp = null;
    }
}
