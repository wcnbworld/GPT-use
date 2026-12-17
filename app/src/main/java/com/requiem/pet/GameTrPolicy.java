package com.requiem.pet;

import org.json.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.regex.*;

/** Pure-Java policy for GAME TR mode: fine text-change detection, English extraction, dedup, and lean prompts. */
final class GameTrPolicy {
    static final long SETTLE_MS = 180L;
    static final long MAX_SETTLE_WAIT_MS = 650L;
    static final int FINE_COLS = 96, FINE_ROWS = 144;
    private static final Pattern WORD_PATTERN = Pattern.compile("[A-Za-z]{2,}");
    private static final Pattern HUD_NOISE = Pattern.compile("^(?:HP|MP|SP|AP|XP|EXP|LV|LVL|FPS|MS|PING|OK|GO|VS|UI|HUD|ATK|DEF|STR|INT|AGI|DEX|VIT|LUK|MAX|MIN|AM|PM|K|M|B|[\\d.,:/%+-]+)+$", Pattern.CASE_INSENSITIVE);

    private ScreenChangePolicy.Signature candidateSig, lastAnalysedSig;
    private String candidateKey = "", lastAnalysedKey = "";
    private String appKey = "";
    private long settledAt, firstChangedAt, nextAt;
    private boolean failed;
    private String waiting = "等待游戏画面";
    private String lastTranslation = "";

    boolean eligible(long now, ScreenChangePolicy.Signature frame, String imageKey, boolean allowed, boolean busy, String app, boolean forced) {
        String key = imageKey == null ? "" : imageKey;
        if (!appKey.equals(app)) {
            reset();
            appKey = app;
        }
        if (!allowed) { candidateSig = null; candidateKey = ""; waiting = "GAME TR 暂停中"; return false; }
        if (frame == null || ScreenChangePolicy.blank(frame)) { waiting = "等待可读取的画面"; return false; }
        if (busy) { waiting = "正在翻译当前画面"; return false; }
        if (forced) { waiting = "立即翻译"; return true; }
        boolean changedFromAnalysed = lastAnalysedSig == null
            || (!key.isEmpty() && !key.equals(lastAnalysedKey))
            || fineDifferent(lastAnalysedSig, frame);
        if (!changedFromAnalysed) {
            candidateSig = frame;
            candidateKey = key;
            firstChangedAt = 0L;
            waiting = "画面未变化，保持静默";
            return false;
        }
        boolean changedFromCandidate = candidateSig == null
            || (!key.isEmpty() && !key.equals(candidateKey))
            || fineDifferent(candidateSig, frame);
        if (changedFromCandidate) {
            if (firstChangedAt == 0L) firstChangedAt = now;
            candidateSig = frame;
            candidateKey = key;
            settledAt = now;
            if (now - firstChangedAt < MAX_SETTLE_WAIT_MS) {
                waiting = "等待画面停稳";
                return false;
            }
        }
        if (now < nextAt) { waiting = failed ? "翻译失败，冷却后重试" : "等待检测间隔"; return false; }
        if (now - settledAt < SETTLE_MS && (firstChangedAt == 0L || now - firstChangedAt < MAX_SETTLE_WAIT_MS)) {
            waiting = "等待画面停稳";
            return false;
        }
        waiting = "检测到新画面";
        return true;
    }

    String waitReason() { return waiting; }
    long waitMs(long now) { return Math.max(50L, nextAt - now); }
    String lastTranslation() { return lastTranslation; }
    void rememberTranslation(String translated) { if (translated != null && !translated.isEmpty()) lastTranslation = translated; }

    void deferUntil(long time) { nextAt = time; }

    void attempted(long now, int intervalSeconds) {
        nextAt = now + Math.max(1, intervalSeconds) * 1000L;
    }

    void completed(long now, ScreenChangePolicy.Signature frame, String imageKey, int intervalSeconds, boolean success) {
        failed = !success;
        firstChangedAt = 0L;
        if (success) {
            if (frame != null) lastAnalysedSig = frame;
            if (imageKey != null) lastAnalysedKey = imageKey;
            nextAt = Math.max(nextAt, now + 350L);
        } else {
            nextAt = Math.max(nextAt, now + 6000L);
        }
    }

    void recheck() { lastAnalysedSig=null; }
    void reset() {
        candidateSig = null;
        lastAnalysedSig = null;
        candidateKey = "";
        lastAnalysedKey = "";
        appKey = "";
        settledAt = 0;
        firstChangedAt = 0;
        nextAt = 0;
        failed = false;
        waiting = "等待游戏画面";
        lastTranslation = "";
    }

    /** High-sensitivity comparison on 32x48 signatures so dialogue text changes inside a fixed box still trigger. */
    static boolean fineDifferent(ScreenChangePolicy.Signature a, ScreenChangePolicy.Signature b) {
        if (a == null || b == null) return true;
        if (a.width != b.width || a.height != b.height) return true;
        int cols = ScreenChangePolicy.COLUMNS, rows = ScreenChangePolicy.ROWS;
        int totalChanged = 0;
        for (int row = 2; row < rows - 2; row++) {
            int rowChanged = 0;
            for (int col = 0; col < cols; col++) {
                int idx = row * cols + col;
                int before = a.colors[idx], after = b.colors[idx];
                if (before == ScreenChangePolicy.MASKED || after == ScreenChangePolicy.MASKED) continue;
                int diff = (Math.abs(((before >> 16) & 255) - ((after >> 16) & 255))
                    + Math.abs(((before >> 8) & 255) - ((after >> 8) & 255))
                    + Math.abs((before & 255) - (after & 255))) / 3;
                if (diff >= 8) {
                    totalChanged++;
                    rowChanged++;
                }
            }
            if (rowChanged >= 2) return true;
        }
        return totalChanged >= 4;
    }

    /** Fast 96x144 masked luminance grid directly from ImageReader RGBA buffer (~0.3ms) to detect 1-line text changes. */
    static byte[] readFineGrid(ByteBuffer bytes, int width, int height, int rowStride, int pixelStride, int screenWidth, int screenHeight, int[] masks) {
        long required = (long) (height - 1) * rowStride + (long) (width - 1) * pixelStride + (pixelStride >= 4 ? 4 : 3);
        if (bytes == null || width < 1 || height < 1 || screenWidth < 1 || screenHeight < 1 || pixelStride < 3 || rowStride < (long) width * pixelStride || required > bytes.remaining() || required < 0) {
            return null;
        }
        int base = bytes.position();
        byte[] grid = new byte[FINE_COLS * FINE_ROWS];
        int[] safeMasks = masks == null ? new int[0] : masks;
        for (int row = 0; row < FINE_ROWS; row++) {
            if (row < 4 || row >= FINE_ROWS - 3) {
                for (int col = 0; col < FINE_COLS; col++) grid[row * FINE_COLS + col] = -1;
                continue;
            }
            int py = Math.min(height - 1, (row * height) / FINE_ROWS);
            int rowBase = base + py * rowStride;
            long sy0 = (long) row * screenHeight / FINE_ROWS;
            long sy1 = (long) (row + 1) * screenHeight / FINE_ROWS;
            for (int col = 0; col < FINE_COLS; col++) {
                long sx0 = (long) col * screenWidth / FINE_COLS;
                long sx1 = (long) (col + 1) * screenWidth / FINE_COLS;
                boolean masked = false;
                for (int i = 0; i + 3 < safeMasks.length; i += 4) {
                    if (sx1 >= safeMasks[i] && sx0 <= safeMasks[i + 2] && sy1 >= safeMasks[i + 1] && sy0 <= safeMasks[i + 3]) {
                        masked = true;
                        break;
                    }
                }
                int idx = row * FINE_COLS + col;
                if (masked) { grid[idx] = -1; continue; }
                int px = Math.min(width - 1, (col * width) / FINE_COLS);
                int off = rowBase + px * pixelStride;
                int r = bytes.get(off) & 255;
                int g = bytes.get(off + 1) & 255;
                int b = bytes.get(off + 2) & 255;
                int luma = (r * 3 + g * 6 + b) / 10;
                grid[idx] = (byte) (luma >> 3);
            }
        }
        return grid;
    }

    /** Detects even tiny text-only changes in a static dialogue box while ignoring masked pet/bubble regions. */
    static boolean fineGridChanged(byte[] prev, byte[] curr) {
        if (prev == null || curr == null || prev.length != curr.length) return true;
        int changed = 0;
        for (int i = 0; i < curr.length; i++) {
            byte a = prev[i], b = curr[i];
            if (a < 0 || b < 0) continue;
            if (Math.abs(a - b) >= 2) {
                changed++;
                if (changed >= 6) return true;
            }
        }
        return false;
    }

    /** Extracts meaningful English lines from raw OCR output, filtering pure HUD counters and noise. */
    static String extractEnglishLines(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) return "";
        String[] lines = rawText.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        StringBuilder out = new StringBuilder();
        int totalWords = 0, totalLetters = 0;
        for (String line : lines) {
            String trimmed = line.trim().replaceAll("\\s+", " ");
            if (trimmed.length() < 2) continue;
            if (trimmed.matches("(?i)(no|go|ok|hi|hey|wait|what|why|who|how|stop|look|here|there|sorry|hello|right|left|stay|come|sure|fine|hurry|ready|jump|move|hide|leave|enter|kill|hit|block|dodge|rest|read|give|find|key|door|gold|quest|skill|magic|clear|again|hold|press|agree|deny|allow|done|great|nice|wow|huh|oh|bye)[.!?…]*")) {
                if(out.length()>0) out.append('\n');
                out.append(trimmed);
                totalWords+=2;
                if(out.length()>1400) break;
                continue;
            }
            if (HUD_NOISE.matcher(trimmed.replace(" ", "")).matches()) continue;
            Matcher m = WORD_PATTERN.matcher(trimmed);
            int words = 0, letters = 0;
            while (m.find()) {
                String w = m.group();
                if (HUD_NOISE.matcher(w).matches()) continue;
                words++;
                letters += w.length();
            }
            if (words == 0 || letters < 3) continue;
            if (out.length() > 0) out.append('\n');
            out.append(trimmed);
            totalWords += words;
            totalLetters += letters;
            if (out.length() > 1400) break;
        }
        if (totalWords >= 2 || totalLetters >= 6 || out.toString().matches("(?i)(save|load|exit|shop|back|quit|play|skip|next|help|equip|start|retry|yes|pause|item|items|menu|fight|run|use|talk|open|close|buy|sell|new|map|hint|take|pick|undo)[.!?]?")) return out.toString();
        return "";
    }

    static boolean isDuplicateText(String a, String b) {
        String na = normalize(a), nb = normalize(b);
        if (na.isEmpty() || nb.isEmpty()) return false;
        return na.equals(nb);
    }

    private static String normalize(String text) {
        if (text == null) return "";
        return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\u4e00-\\u9fff]+", "");
    }

    /** Cleans model output; returns empty string when model signals silence or no English found. */
    static String cleanTranslation(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        if (s.startsWith("```")) {
            s = s.replaceAll("^```[a-zA-Z]*\\s*", "").replaceAll("\\s*```$", "").trim();
        }
        if (s.contains("[SILENT]") || s.equalsIgnoreCase("SILENT") || s.equalsIgnoreCase("NONE")) return "";
        if (s.matches("^(?:画面中)?(?:没有|未检测到|无)(?:需要翻译的|新的)?(?:有效)?英文.*")) return "";
        if (s.length() > 420) s = s.substring(0, 419).trim() + "…";
        return s;
    }

    /** Builds a minimal, low-latency vision translation request (no persona/memory/history bloat). */
    static JSONObject visionRequest(String model, String imageBase64, String previousTranslation) throws Exception {
        String system = "你是游戏实时英文翻译助手（GAME TR 模式）。请检查整张游戏截图中的所有英文文字（包括像素字体、点阵字、艺术字、描边发光字、对话框字幕、菜单项、任务与道具说明）。\n"
            + "规则：\n"
            + "1. 如果画面中存在可读且需要翻译的英文内容，且与上一条已翻译结果不同，请直接输出准确、自然、简明扼要的中文翻译；有多条词条或选项时用短换行分隔。\n"
            + "2. 不要加任何寒暄、解释、前缀或复述英文原文，直接给中文译文。\n"
            + "3. 忽略桌宠自身与桌宠气泡里的中文，忽略纯数字/血条/FPS/单个字母。\n"
            + "4. 如果画面中没有需要翻译的英文，或英文内容与上一条已翻译结果完全相同，只输出 [SILENT]。";
        String userPrompt = (previousTranslation == null || previousTranslation.isEmpty())
            ? "翻译当前游戏画面里的英文；若没有有效英文只输出 [SILENT]。"
            : "上一条已翻译结果：" + previousTranslation + "\n请翻译当前画面里的新英文；若无英文或内容未变只输出 [SILENT]。";
        JSONArray content = new JSONArray()
            .put(new JSONObject().put("type", "text").put("text", userPrompt))
            .put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject()
                .put("url", "data:image/jpeg;base64," + imageBase64).put("detail", "auto")));
        JSONArray messages = new JSONArray()
            .put(new JSONObject().put("role", "system").put("content", system))
            .put(new JSONObject().put("role", "user").put("content", content));
        JSONObject body = new JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("stream", false)
            .put("temperature", 0.1)
            .put(model.startsWith("gpt-5") || model.matches("o[134].*") ? "max_completion_tokens" : "max_tokens", 200);
        if (model.startsWith("doubao-seed-") || model.startsWith("deepseek-") && (AiProtocol.vision(model) || "deepseek-v4-pro".equals(model))) {
            body.put("thinking", new JSONObject().put("type", "disabled"));
        }
        return body;
    }

    /** Builds a minimal, low-latency text-only translation request for OCR mode. */
    static JSONObject ocrTextRequest(String model, String englishText, String previousTranslation) throws Exception {
        String system = "你是游戏实时英文翻译助手（GAME TR 模式）。将提取到的游戏英文文本准确、自然地翻译成简明中文。\n"
            + "直接输出译文，不要解释、不要加前缀、不要复述英文；自动修正轻微 OCR 拼写误差。如果文本只是无意义乱码或与上一条翻译内容相同，只输出 [SILENT]。";
        String userPrompt = (previousTranslation == null || previousTranslation.isEmpty())
            ? "待翻译英文：\n" + englishText
            : "上一条译文：" + previousTranslation + "\n待翻译新英文：\n" + englishText;
        JSONArray messages = new JSONArray()
            .put(new JSONObject().put("role", "system").put("content", system))
            .put(new JSONObject().put("role", "user").put("content", userPrompt));
        JSONObject body = new JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("stream", false)
            .put("temperature", 0.1)
            .put(model.startsWith("gpt-5") || model.matches("o[134].*") ? "max_completion_tokens" : "max_tokens", 200);
        if (model.startsWith("doubao-seed-") || model.startsWith("deepseek-") && (AiProtocol.vision(model) || "deepseek-v4-pro".equals(model))) {
            body.put("thinking", new JSONObject().put("type", "disabled"));
        }
        return body;
    }
}
