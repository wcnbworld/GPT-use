package com.requiem.pet;

import ai.onnxruntime.*;
import android.content.Context;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Local offline OPUS-MT (en->zh) INT8 ONNX translator with on-demand model download. */
final class GameTrOpusNmt {
    private static final String[] MIRRORS = {
        "https://hf-mirror.com/Xenova/opus-mt-en-zh/resolve/main/",
        "https://huggingface.co/Xenova/opus-mt-en-zh/resolve/main/"
    };
    private static final String[][] FILES = {
        { "tokenizer.json", "tokenizer.json", "1000000" },
        { "onnx/encoder_model_int8.onnx", "encoder.onnx", "20000000" },
        { "onnx/decoder_model_quantized.onnx", "decoder.onnx", "20000000" }
    };
    private static final Set<String> ENCODER_OUT = Collections.singleton("last_hidden_state");
    private static final Set<String> DECODER_OUT = Collections.singleton("logits");
    private static final int MAX_NEW_TOKENS = 64;
    private static final long MAX_DECODE_MS = 3500L;

    private final File dir;
    private final ExecutorService downloadExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean downloading = new AtomicBoolean(false);
    private volatile String status = "";
    private OrtEnvironment env;
    private OrtSession encoder;
    private OrtSession decoder;
    private GameTrOpusTokenizer tokenizer;

    GameTrOpusNmt(Context context) {
        dir = new File(context.getNoBackupFilesDir(), "opus-mt-en-zh-int8");
        refreshStatus();
    }

    boolean ready() {
        for (String[] f : FILES) {
            File target = new File(dir, f[1]);
            long minBytes = Long.parseLong(f[2]);
            if (!target.isFile() || target.length() < minBytes) return false;
        }
        return true;
    }

    boolean downloading() { return downloading.get(); }

    String status() { return status; }

    private void refreshStatus() {
        if (downloading.get()) return;
        if (ready()) {
            long total = 0;
            for (String[] f : FILES) total += new File(dir, f[1]).length();
            status = "OPUS-MT INT8 离线模型已就绪（约 " + Math.max(1, Math.round(total / (1024f * 1024f))) + " MB）";
        } else {
            status = "未下载 OPUS-MT INT8 离线模型（约 113 MB，零流量离线翻译）";
        }
    }

    String startDownload(Runnable onUpdate) {
        if (ready()) {
            refreshStatus();
            return "";
        }
        if (!downloading.compareAndSet(false, true)) {
            return "OPUS-MT INT8 模型正在下载中";
        }
        status = "准备下载 OPUS-MT INT8 离线模型（约 113 MB）…";
        if (onUpdate != null) onUpdate.run();
        downloadExecutor.execute(() -> {
            try {
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new IOException("无法创建离线模型目录");
                }
                for (int i = 0; i < FILES.length; i++) {
                    String remote = FILES[i][0];
                    File dest = new File(dir, FILES[i][1]);
                    long minBytes = Long.parseLong(FILES[i][2]);
                    if (dest.isFile() && dest.length() >= minBytes) continue;
                    downloadWithMirrors(remote, dest, minBytes, i + 1, FILES.length, onUpdate);
                }
                downloading.set(false);
                refreshStatus();
            } catch (Exception ex) {
                downloading.set(false);
                String msg = ex.getMessage();
                status = "OPUS-MT INT8 下载失败：" + (msg == null || msg.isEmpty() ? "请检查网络后重试" : msg);
            }
            if (onUpdate != null) onUpdate.run();
        });
        return "";
    }

    private void downloadWithMirrors(String remote, File dest, long minBytes, int index, int total, Runnable onUpdate) throws Exception {
        Exception lastError = null;
        for (String mirror : MIRRORS) {
            File part = new File(dir, dest.getName() + ".part");
            try {
                downloadFile(mirror + remote, part, index, total, onUpdate);
                if (part.length() < minBytes) {
                    throw new IOException("文件大小异常（可能被网络拦截）");
                }
                if (dest.exists() && !dest.delete()) {
                    throw new IOException("无法替换旧模型文件");
                }
                if (!part.renameTo(dest)) {
                    throw new IOException("模型文件写入失败");
                }
                return;
            } catch (Exception ex) {
                lastError = ex;
                if (part.exists()) part.delete();
            }
        }
        throw lastError == null ? new IOException("下载失败") : lastError;
    }

    private void downloadFile(String urlStr, File part, int index, int total, Runnable onUpdate) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "RequiemPet-Android/1.0");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code);
            }
            long contentLen = conn.getContentLengthLong();
            long received = 0;
            int lastPct = -1;
            try (InputStream in = new BufferedInputStream(conn.getInputStream());
                 FileOutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[32768];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    received += n;
                    if (contentLen > 0) {
                        int pct = (int) Math.min(100, (received * 100L) / contentLen);
                        if (pct >= lastPct + 5 || pct == 100) {
                            lastPct = pct;
                            status = "正在下载 OPUS-MT INT8 (" + index + "/" + total + ") " + pct + "%…";
                            if (onUpdate != null) onUpdate.run();
                        }
                    } else if (received % (1024 * 1024) < 32768) {
                        status = "正在下载 OPUS-MT INT8 (" + index + "/" + total + ") " + (received / (1024 * 1024)) + " MB…";
                        if (onUpdate != null) onUpdate.run();
                    }
                }
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    synchronized String remove() {
        if (downloading.get()) return "正在下载中，请稍后再删除";
        closeSessions();
        if (dir.isDirectory()) {
            File[] children = dir.listFiles();
            if (children != null) {
                for (File f : children) f.delete();
            }
            dir.delete();
        }
        refreshStatus();
        return "";
    }

    synchronized void closeSessions() {
        if (encoder != null) {
            try { encoder.close(); } catch (Exception ignored) {}
            encoder = null;
        }
        if (decoder != null) {
            try { decoder.close(); } catch (Exception ignored) {}
            decoder = null;
        }
        tokenizer = null;
    }

    private synchronized void ensureLoaded() throws Exception {
        if (!ready()) throw new IllegalStateException("请先在 GAME TR 设置中下载 OPUS-MT INT8 离线模型");
        if (tokenizer == null) {
            tokenizer = GameTrOpusTokenizer.fromFile(new File(dir, "tokenizer.json"));
        }
        if (env == null) {
            env = OrtEnvironment.getEnvironment();
        }
        if (encoder == null || decoder == null) {
            int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
            try (OrtSession.SessionOptions opts = new OrtSession.SessionOptions()) {
                opts.setIntraOpNumThreads(threads);
                opts.setInterOpNumThreads(1);
                if (encoder == null) {
                    encoder = env.createSession(new File(dir, "encoder.onnx").getAbsolutePath(), opts);
                }
                if (decoder == null) {
                    decoder = env.createSession(new File(dir, "decoder.onnx").getAbsolutePath(), opts);
                }
            }
        }
    }

    synchronized String translate(String english) throws Exception {
        return translate(english, () -> false);
    }

    synchronized String translate(String english, java.util.function.BooleanSupplier cancelled) throws Exception {
        if (english == null || english.trim().isEmpty()) return "";
        // OCR has already joined wrapped lines using their coordinates. Keep distinct blocks separate.
        String merged = english.trim();
        String instantAll = GameTrOfflineText.lookupUiTerm(merged);
        if (instantAll != null) return instantAll;
        if (cancelled != null && cancelled.getAsBoolean()) return "";
        ensureLoaded();
        String[] lines = merged.split("\n");
        StringBuilder out = new StringBuilder();
        for (String line : lines) {
            if (cancelled != null && cancelled.getAsBoolean()) return "";
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String instant = GameTrOfflineText.lookupUiTerm(trimmed);
            String zh = instant != null ? instant : translateSentence(trimmed, cancelled);
            if (!zh.isEmpty()) {
                if (out.length() > 0) out.append('\n');
                out.append(zh);
            }
        }
        return out.toString().trim();
    }

    private String translateSentence(String sentence, java.util.function.BooleanSupplier cancelled) throws Exception {
        long[] inIds = tokenizer.encode(sentence);
        if (inIds.length <= 1) return "";
        long[] attn = new long[inIds.length];
        Arrays.fill(attn, 1L);
        long[] encShape = new long[] { 1L, inIds.length };

        float[] encHidden;
        long[] encHiddenShape;
        try (OnnxTensor inTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(inIds), encShape);
             OnnxTensor attnTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(attn), encShape)) {
            Map<String, OnnxTensor> encInputs = new HashMap<>(4);
            encInputs.put("input_ids", inTensor);
            encInputs.put("attention_mask", attnTensor);
            try (OrtSession.Result encRes = encoder.run(encInputs, ENCODER_OUT)) {
                OnnxTensor hiddenTensor = (OnnxTensor) encRes.get(0);
                FloatBuffer fb = hiddenTensor.getFloatBuffer();
                encHidden = new float[fb.remaining()];
                fb.get(encHidden);
                int hiddenDim = encHidden.length / inIds.length;
                encHiddenShape = new long[] { 1L, inIds.length, hiddenDim };
            }
        }

        int maxSteps = Math.min(MAX_NEW_TOKENS, inIds.length * 2 + 12);
        long deadline = android.os.SystemClock.uptimeMillis() + MAX_DECODE_MS;
        int vocabSize = tokenizer.vocabSize();
        long[] generated = new long[maxSteps + 1];
        generated[0] = GameTrOpusTokenizer.DECODER_START_ID;
        int decLen = 1;
        long lastToken = -1;
        int repeatCount = 0;

        try (OnnxTensor encHiddenTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(encHidden), encHiddenShape);
             OnnxTensor encAttnTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(attn), encShape)) {
            for (int step = 0; step < maxSteps; step++) {
                if (cancelled != null && cancelled.getAsBoolean()) return "";
                if (android.os.SystemClock.uptimeMillis() > deadline) break;
                long[] curIds = Arrays.copyOf(generated, decLen);
                long[] decShape = new long[] { 1L, decLen };
                long nextId;
                try (OnnxTensor decInTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(curIds), decShape)) {
                    Map<String, OnnxTensor> decInputs = new HashMap<>(4);
                    decInputs.put("input_ids", decInTensor);
                    decInputs.put("encoder_hidden_states", encHiddenTensor);
                    decInputs.put("encoder_attention_mask", encAttnTensor);
                    try (OrtSession.Result decRes = decoder.run(decInputs, DECODER_OUT)) {
                        OnnxTensor logitsTensor = (OnnxTensor) decRes.get(0);
                        FloatBuffer logits = logitsTensor.getFloatBuffer();
                        int offset = (decLen - 1) * vocabSize;
                        int bestIdx = 0;
                        float bestVal = Float.NEGATIVE_INFINITY;
                        for (int v = 0; v < vocabSize; v++) {
                            float val = logits.get(offset + v);
                            if (val > bestVal) {
                                bestVal = val;
                                bestIdx = v;
                            }
                        }
                        nextId = bestIdx;
                    }
                }
                if (nextId == GameTrOpusTokenizer.EOS_ID) break;
                if (nextId == lastToken) {
                    repeatCount++;
                    if (repeatCount >= 4) break;
                } else {
                    lastToken = nextId;
                    repeatCount = 1;
                }
                generated[decLen++] = nextId;
            }
        }
        if (decLen <= 1) return "";
        return tokenizer.decode(Arrays.copyOfRange(generated, 1, decLen));
    }
}
