package com.requiem.pet;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.function.LongConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.net.ssl.HttpsURLConnection;

/** Installs the pinned Kokoro v1.0 INT8 resources in private storage. */
final class KokoroVoicePack {
    static final String VOICE = "kokoro-xiaoxiao";
    static final int SPEAKER = 47;
    private static final String VERSION = "kokoro-v1-int8";
    private static final String SOURCE =
        "https://huggingface.co/csukuangfj/kokoro-int8-multi-lang-v1_0/resolve/57adb37fc0e8d4bd430cfc1b8f8c2294945b9af2/";
    private static final Asset[] ASSETS = {
        new Asset("model.int8.onnx", 114202993, "75635ea3b85a32d00094dcdd61a258aba87c160f7c264c304a7b3ae9d734195e"),
        new Asset("voices.bin", 28200960, "1c5a5b983d3d50d8586d437a51f3faa2da7919ce76a013c081e65671a3447c29"),
        new Asset("lexicon-us-en.txt", 5956885, "7daaab53a181be9885b853a8582bf1838186317e5dadacbcef9c426d6fa0da14"),
        new Asset("lexicon-zh.txt", 2365182, "902bc2d20ac7c449c5ecbbbb23c89d12119c03ed5b8ed27f114f0260c9e35229"),
        new Asset("tokens.txt", 687, "6ebb6bb288f20f3ae8d004d3c2ca27697da27c037d75e81a60e2a6a663f95425"),
        new Asset("phone-zh.fst", 88630, "1ac2b6fa56b1442320c4de7db08353bab8963a2b57f365eebcdd3a2d3562f8d7"),
        new Asset("date-zh.fst", 59154, "eb8aa079ae3cb81d8f4404992f39d61a0cb990947512b5b8d1e54d1f6980e718"),
        new Asset("number-zh.fst", 64482, "743f402181fcfebf76cc2f0546b71fa26476e626fbe4e460fb7b4c3a7a8bd5bd"),
        new Asset("LICENSE", 11358, "cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30")
    };
    private static final long DOWNLOAD_BYTES = 150950331;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(
        task -> new Thread(task, "KokoroVoicePack"));
    private enum Operation { DOWNLOAD, IMPORT, REMOVE }
    private static volatile Operation operation;
    private static volatile String status = "";

    static final class Asset {
        final String name;
        final long size;
        final String sha256;

        Asset(String name, long size, String sha256) {
            this.name = name;
            this.size = size;
            this.sha256 = sha256;
        }
    }

    static File directory(Context context) {
        return new File(context.getNoBackupFilesDir(), VERSION);
    }

    static boolean installed(Context context) {
        if (operation == Operation.REMOVE) return false;
        File root = directory(context);
        if (!root.isDirectory()) return false;
        for (Asset asset : ASSETS) {
            if (new File(root, asset.name).length() != asset.size) return false;
        }
        return true;
    }

    private static File staging(Context context, String suffix) {
        return new File(context.getNoBackupFilesDir(), VERSION + suffix);
    }

    static boolean busy() { return operation != null; }

    static boolean removable(Context context) {
        return directory(context).exists() || staging(context, ".download").exists()
            || staging(context, ".import").exists() || staging(context, ".remove").exists();
    }

    static JSONObject snapshot(Context context) {
        return JsonData.object("installed", installed(context), "busy", busy(),
            "removable", removable(context), "status", status);
    }

    static void download(Context context, Runnable changed) {
        if (!installed(context)) start(context, changed, Operation.DOWNLOAD, null);
    }

    static void importZip(Context context, Uri source, Runnable changed) {
        if (!installed(context)) start(context, changed, Operation.IMPORT, source);
    }

    static void remove(Context context, Runnable changed) {
        if (removable(context)) start(context, changed, Operation.REMOVE, null);
    }

    /** Called from the UI thread. Work can outlive the settings screen. */
    private static void start(Context context, Runnable changed, Operation task, Uri source) {
        if (busy()) return;
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        Runnable notifyProgress = () -> main.post(changed);
        operation = task;
        status = task == Operation.DOWNLOAD ? "正在准备下载晓晓…"
            : task == Operation.IMPORT ? "正在读取晓晓 ZIP…" : "正在卸载晓晓…";
        changed.run();
        Runnable work = () -> {
            try {
                if (task == Operation.DOWNLOAD) {
                    downloadFiles(app, notifyProgress);
                    status = "";
                } else if (task == Operation.IMPORT) {
                    importFiles(app, source, notifyProgress);
                    status = "晓晓已导入";
                } else {
                    removeFiles(app);
                    status = "晓晓已卸载";
                }
            } catch (IOException | RuntimeException failure) {
                Log.w("KokoroVoicePack", "Kokoro voice operation failed: " + task, failure);
                status = failure instanceof SpaceException ? "空间不足，请释放后重试"
                    : task == Operation.DOWNLOAD ? "晓晓下载失败，请检查网络后重试"
                    : task == Operation.IMPORT ? "导入失败，请选择完整的 Kokoro v1.0 INT8 晓晓 ZIP"
                    : "卸载未完成，请重试";
            } finally {
                operation = null;
                main.post(changed);
            }
        };
        if (task == Operation.REMOVE) OfflineChatSpeech.releaseIdleModel(() -> WORKER.execute(work));
        else WORKER.execute(work);
    }

    private static void downloadFiles(Context context, Runnable changed) throws IOException {
        File staging = staging(context, ".download");
        prepareDirectory(staging);
        long complete = 0;
        for (Asset asset : ASSETS) {
            File dest = new File(staging, asset.name);
            if (dest.length() != asset.size) fetch(asset, dest, complete, changed);
            complete += asset.size;
            progress(complete, changed);
        }
        publish(context, staging);
    }

    private static void importFiles(Context context, Uri source, Runnable changed) throws IOException {
        File staging = staging(context, ".import");
        deletePackDirectory(staging);
        prepareDirectory(staging);
        try {
            if (staging.getUsableSpace() < DOWNLOAD_BYTES + 5_000_000) throw new SpaceException();
            try (InputStream input = context.getContentResolver().openInputStream(source)) {
                if (input == null) throw new IOException("Cannot open voice ZIP");
                extract(input, staging, ASSETS, received -> progress(received, changed));
            }
            publish(context, staging);
        } finally {
            deletePackDirectory(staging);
        }
    }

    private static void prepareDirectory(File directory) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create model staging directory");
    }

    private static void publish(Context context, File staging) throws IOException {
        File target = directory(context);
        if (target.exists() && !installed(context)) deletePackDirectory(target);
        Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
    }

    private static void removeFiles(Context context) throws IOException {
        File target = directory(context);
        File removed = staging(context, ".remove");
        deletePackDirectory(removed);
        if (target.exists()) {
            Files.move(target.toPath(), removed.toPath(), StandardCopyOption.ATOMIC_MOVE);
            deletePackDirectory(removed);
        }
        deletePackDirectory(staging(context, ".download"));
        deletePackDirectory(staging(context, ".import"));
    }

    private static void deletePackDirectory(File directory) throws IOException {
        if (!directory.exists()) return;
        try (java.nio.file.DirectoryStream<java.nio.file.Path> files = Files.newDirectoryStream(directory.toPath())) {
            for (java.nio.file.Path file : files) Files.deleteIfExists(file);
        }
        Files.deleteIfExists(directory.toPath());
    }

    static void extract(InputStream input, File staging, Asset[] assets, LongConsumer progress) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(input)) {
            String folder = null;
            boolean directorySeen = false;
            Set<String> found = new HashSet<>();
            long complete = 0;
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String path = entry.getName();
                int slash = path.indexOf('/');
                String prefix = slash < 0 ? "" : path.substring(0, slash + 1);
                if (slash >= 0 && (!prefix.matches("[A-Za-z0-9._-]{1,100}/") || "./".equals(prefix) || "../".equals(prefix)))
                    throw new IOException("Invalid voice ZIP folder");
                if (folder == null) folder = prefix;
                if (!folder.equals(prefix)) throw new IOException("Mixed voice ZIP folders");
                if (entry.isDirectory()) {
                    if (directorySeen || !path.equals(prefix) || zip.read() != -1) throw new IOException("Invalid voice ZIP directory");
                    directorySeen = true;
                    continue;
                }
                String name = path.substring(prefix.length());
                Asset asset = null;
                for (Asset expected : assets) {
                    if (expected.name.equals(name)) { asset = expected; break; }
                }
                if (asset == null || !found.add(name)) throw new IOException("Unexpected or duplicate voice ZIP entry");
                copyVerified(zip, new File(staging, asset.name), asset, complete, progress);
                complete += asset.size;
            }
            if (found.size() != assets.length) throw new IOException("Incomplete voice ZIP");
        }
    }

    private static void fetch(Asset asset, File dest, long complete, Runnable changed) throws IOException {
        File part = new File(dest.getParentFile(), asset.name + ".part");
        Files.deleteIfExists(part.toPath());
        if (dest.getParentFile().getUsableSpace() < asset.size + 5_000_000)
            throw new SpaceException();
        HttpsURLConnection connection = (HttpsURLConnection) new URL(SOURCE + asset.name).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("Accept-Encoding", "identity");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Voice file HTTP " + connection.getResponseCode());
            try (InputStream in = connection.getInputStream()) {
                copyVerified(in, part, asset, complete, received -> progress(received, changed));
            }
            Files.move(part.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            connection.disconnect();
            Files.deleteIfExists(part.toPath());
        }
    }

    private static void copyVerified(InputStream input, File destination, Asset asset, long complete,
                                     LongConsumer progress) throws IOException {
        MessageDigest digest = newDigest();
        DigestInputStream in = new DigestInputStream(input, digest);
        try (FileOutputStream out = new FileOutputStream(destination)) {
            byte[] buffer = new byte[64 * 1024];
            long received = 0;
            int count;
            while ((count = in.read(buffer)) != -1) {
                received += count;
                if (received > asset.size) throw new IOException("Oversized voice file");
                out.write(buffer, 0, count);
                progress.accept(complete + received);
            }
            if (received != asset.size || !asset.sha256.equals(hex(digest.digest())))
                throw new IOException("Invalid voice file " + asset.name);
        }
    }

    private static void progress(long received, Runnable changed) {
        int percent = (int) Math.min(95, (received * 100 / DOWNLOAD_BYTES) / 5 * 5);
        String next = (operation == Operation.IMPORT ? "正在导入晓晓 " : "正在下载晓晓 ") + percent + "%";
        if (!next.equals(status)) {
            status = next;
            changed.run();
        }
    }

    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            text.append(Character.forDigit((value >>> 4) & 15, 16));
            text.append(Character.forDigit(value & 15, 16));
        }
        return text.toString();
    }

    private static final class SpaceException extends IOException {}
}
