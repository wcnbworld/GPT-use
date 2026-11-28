package com.requiem.pet;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class KokoroVoicePackTest {
    @Rule public TemporaryFolder files = new TemporaryFolder();

    private static final KokoroVoicePack.Asset[] REQUIRED = {
        new KokoroVoicePack.Asset("model.int8.onnx", 3, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),
        new KokoroVoicePack.Asset("voices.bin", 3, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    };

    @Test public void importsOnlyVerifiedFilesFromRootOrOneFolder() throws IOException {
        for (String prefix : new String[]{"", "kokoro-v1/"}) {
            File staging = files.newFolder();
            ByteArrayInputStream archive = prefix.isEmpty()
                ? zip("model.int8.onnx", "abc", "voices.bin", "abc")
                : zip(prefix, "", prefix+"model.int8.onnx", "abc", prefix+"voices.bin", "abc");
            KokoroVoicePack.extract(archive, staging, REQUIRED, ignored -> {});
            assertEquals("abc", new String(Files.readAllBytes(new File(staging,"model.int8.onnx").toPath()), StandardCharsets.UTF_8));
            assertEquals(2, staging.list().length);
        }
    }

    @Test public void rejectsMissingFilesAndFilesWithWrongSizeOrHash() throws IOException {
        reject("model.int8.onnx", "abc");
        reject("model.int8.onnx", "abc", "voices.bin", "xyz");
        reject("model.int8.onnx", "abc", "voices.bin", "abcd");
    }

    @Test public void rejectsTraversalAndUnexpectedFiles() throws IOException {
        reject("../model.int8.onnx", "abc");
        reject("model.int8.onnx", "abc", "nested/voices.bin", "abc");
        reject("model.int8.onnx", "abc", "voices.bin", "abc", "extra.txt", "");
        assertFalse(new File(files.getRoot(),"model.int8.onnx").exists());
    }

    private void reject(String... entries) throws IOException {
        File staging = files.newFolder();
        assertThrows(IOException.class, () -> KokoroVoicePack.extract(zip(entries), staging, REQUIRED, ignored -> {}));
    }

    private static ByteArrayInputStream zip(String... entries) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (int i = 0; i < entries.length; i += 2) {
                zip.putNextEntry(new ZipEntry(entries[i]));
                zip.write(entries[i+1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return new ByteArrayInputStream(buffer.toByteArray());
    }
}
