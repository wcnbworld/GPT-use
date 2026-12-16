package com.requiem.pet;

import android.graphics.*;
import android.util.Base64;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import java.util.concurrent.TimeUnit;

/** Offline ML Kit OCR helper for GAME TR standard mode (zero API cost when no English is present). */
final class GameTrOcr {
    private static volatile TextRecognizer recognizer;

    private static synchronized TextRecognizer client() {
        if (recognizer == null) {
            recognizer = TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
        }
        return recognizer;
    }

    static String extractEnglish(String base64Jpeg) {
        if (base64Jpeg == null || base64Jpeg.isEmpty()) return "";
        Bitmap raw = null;
        Bitmap scaled = null;
        try {
            byte[] bytes = Base64.decode(base64Jpeg, Base64.DEFAULT);
            raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (raw == null) return "";
            Bitmap target = raw;
            if (raw.getWidth() > 0 && raw.getWidth() < 900) {
                int nw = Math.min(1440, Math.round(raw.getWidth() * 1.5f));
                int nh = Math.max(1, Math.round(raw.getHeight() * (nw / (float) raw.getWidth())));
                scaled = Bitmap.createScaledBitmap(raw, nw, nh, false);
                target = scaled;
            }
            Text result = Tasks.await(client().process(InputImage.fromBitmap(target, 0)), 4, TimeUnit.SECONDS);
            return GameTrPolicy.extractEnglishLines(result == null ? "" : result.getText());
        } catch (Exception ignored) {
            return "";
        } finally {
            if (scaled != null && !scaled.isRecycled()) scaled.recycle();
            if (raw != null && !raw.isRecycled()) raw.recycle();
        }
    }
}
