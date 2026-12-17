package com.requiem.pet;

import android.content.Context;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** Fast on-device offline translator backed by Google ML Kit Translate (~30 MB, ~30-80 ms/sentence). */
final class GameTrOpusNmt {
    private final File legacyOpusDir;
    private final ExecutorService modelExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "game-tr-mlkit-model");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean downloading = new AtomicBoolean(false);
    private volatile boolean modelReady = false;
    private volatile String status = "正在检查 ML Kit 离线翻译包状态…";
    private Translator translator;

    GameTrOpusNmt(Context context) {
        legacyOpusDir = new File(context.getNoBackupFilesDir(), "opus-mt-en-zh-int8");
        modelExecutor.execute(() -> {
            cleanupLegacyOpus();
            checkDownloadedSync();
        });
    }

    private void cleanupLegacyOpus() {
        if (!legacyOpusDir.isDirectory()) return;
        File[] children = legacyOpusDir.listFiles();
        if (children != null) {
            for (File f : children) f.delete();
        }
        legacyOpusDir.delete();
    }

    private boolean checkDownloadedSync() {
        try {
            RemoteModelManager manager = RemoteModelManager.getInstance();
            TranslateRemoteModel zhModel = new TranslateRemoteModel.Builder(TranslateLanguage.CHINESE).build();
            boolean downloaded = Boolean.TRUE.equals(Tasks.await(manager.isModelDownloaded(zhModel), 5, TimeUnit.SECONDS));
            modelReady = downloaded;
            if (!downloading.get()) {
                status = downloaded
                    ? "ML Kit 离线翻译包已就绪（约 30 MB · 极速离线）"
                    : "未下载 ML Kit 离线翻译包（约 30 MB · 极速免费离线）";
            }
            return downloaded;
        } catch (Exception ex) {
            if (!downloading.get()) {
                status = modelReady
                    ? "ML Kit 离线翻译包已就绪（约 30 MB · 极速离线）"
                    : "未下载 ML Kit 离线翻译包（约 30 MB · 极速免费离线）";
            }
            return modelReady;
        }
    }

    boolean ready() { return modelReady; }

    boolean downloading() { return downloading.get(); }

    String status() { return status; }

    String startDownload(Runnable onUpdate) {
        if (modelReady) {
            status = "ML Kit 离线翻译包已就绪（约 30 MB · 极速离线）";
            if (onUpdate != null) onUpdate.run();
            return "";
        }
        if (!downloading.compareAndSet(false, true)) {
            return "ML Kit 离线翻译包正在下载中";
        }
        status = "正在下载 ML Kit 英→中离线翻译包（约 30 MB）…";
        if (onUpdate != null) onUpdate.run();
        modelExecutor.execute(() -> {
            try {
                cleanupLegacyOpus();
                Translator client = ensureClient();
                DownloadConditions conditions = new DownloadConditions.Builder().build();
                Tasks.await(client.downloadModelIfNeeded(conditions), 180, TimeUnit.SECONDS);
                modelReady = true;
                downloading.set(false);
                status = "ML Kit 离线翻译包已就绪（约 30 MB · 极速离线）";
            } catch (Exception ex) {
                downloading.set(false);
                String msg = ex.getMessage();
                status = "ML Kit 离线包下载失败：" + (msg == null || msg.isEmpty() ? "请检查网络（需可访问 Google 服务）后重试" : msg);
            }
            if (onUpdate != null) onUpdate.run();
        });
        return "";
    }

    String remove() {
        if (downloading.get()) return "正在下载中，请稍后再卸载";
        closeSessions();
        modelReady = false;
        status = "正在卸载 ML Kit 离线翻译包…";
        modelExecutor.execute(() -> {
            try {
                cleanupLegacyOpus();
                RemoteModelManager manager = RemoteModelManager.getInstance();
                TranslateRemoteModel zhModel = new TranslateRemoteModel.Builder(TranslateLanguage.CHINESE).build();
                Tasks.await(manager.deleteDownloadedModel(zhModel), 15, TimeUnit.SECONDS);
            } catch (Exception ignored) { }
            modelReady = false;
            status = "未下载 ML Kit 离线翻译包（约 30 MB · 极速免费离线）";
        });
        return "";
    }

    synchronized void closeSessions() {
        if (translator != null) {
            try { translator.close(); } catch (Exception ignored) { }
            translator = null;
        }
    }

    private synchronized Translator ensureClient() {
        if (translator == null) {
            TranslatorOptions options = new TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.CHINESE)
                .build();
            translator = Translation.getClient(options);
        }
        return translator;
    }

    synchronized String translate(String english) throws Exception {
        return translate(english, () -> false);
    }

    synchronized String translate(String english, BooleanSupplier cancelled) throws Exception {
        if (english == null || english.trim().isEmpty()) return "";
        // Preserve bounding-box line breaks from GameTrTextLayout.mergeBlocks instead of re-merging separate menu items.
        String merged = GameTrOfflineText.fixOcrNoise(english.replace("\r\n", "\n").replace('\r', '\n'));
        String instantAll = GameTrOfflineText.lookupUiTerm(merged);
        if (instantAll != null) return instantAll;
        if (cancelled != null && cancelled.getAsBoolean()) return "";
        if (!modelReady && !checkDownloadedSync()) {
            throw new IllegalStateException("请先在 GAME TR 设置中下载 ML Kit 离线翻译包（约 30 MB）");
        }
        Translator client = ensureClient();
        String[] lines = merged.split("\n");
        StringBuilder out = new StringBuilder();
        for (String line : lines) {
            if (cancelled != null && cancelled.getAsBoolean()) return "";
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String instant = GameTrOfflineText.lookupUiTerm(trimmed);
            String zh = instant != null ? instant : Tasks.await(client.translate(trimmed), 4, TimeUnit.SECONDS);
            if (zh != null) {
                zh = zh.trim();
                if (!zh.isEmpty()) {
                    if (out.length() > 0) out.append('\n');
                    out.append(zh);
                }
            }
        }
        return out.toString().trim();
    }
}
