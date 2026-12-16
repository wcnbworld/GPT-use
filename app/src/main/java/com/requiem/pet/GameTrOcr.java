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

    static final class Scan {
        final String text;
        final Rect bounds = new Rect();
        boolean uncertain;
        String crop;

        Scan(Text result) {
            text = GameTrPolicy.extractEnglishLines(result.getText());
            for (Text.TextBlock block : result.getTextBlocks()) {
                for (Text.Line line : block.getLines()) {
                    if (!line.getText().matches(".*[A-Za-z]{2,}.*")) continue;
                    if (line.getBoundingBox() != null) bounds.union(line.getBoundingBox());
                    float confidence = line.getConfidence();
                    if (confidence > 0 && confidence < .68f) uncertain = true;
                }
            }
        }
    }

    private static Scan read(Bitmap bitmap) throws Exception {
        return new Scan(Tasks.await(client().process(InputImage.fromBitmap(bitmap, 0)), 4, TimeUnit.SECONDS));
    }

    // Retry only weak reads. Keep the colour source intact for artwork and highlighted options.
    private static Scan enhanced(Bitmap source) throws Exception {
        Bitmap gray = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            // Local contrast: centre each small tile on its own luminance, not the whole scene.
            int[] pixels = new int[48 * 48];
            for (int y = 0; y < source.getHeight(); y += 48) {
                int height = Math.min(48, source.getHeight() - y);
                for (int x = 0; x < source.getWidth(); x += 48) {
                    int width = Math.min(48, source.getWidth() - x);
                    source.getPixels(pixels, 0, width, x, y, width, height);
                    int count = width * height;
                    int sum = 0;
                    for (int i = 0; i < count; i++) {
                        int color = pixels[i];
                        int luma = (3 * Color.red(color) + 6 * Color.green(color) + Color.blue(color)) / 10;
                        pixels[i] = luma;
                        sum += luma;
                    }
                    int mean = sum / count;
                    for (int i = 0; i < count; i++) {
                        int value = Math.max(0, Math.min(255, pixels[i] + (pixels[i] - mean) / 2));
                        pixels[i] = Color.rgb(value, value, value);
                    }
                    gray.setPixels(pixels, 0, width, x, y, width, height);
                }
            }
            return read(gray);
        } finally {
            gray.recycle();
        }
    }

    static Scan scan(String jpeg, boolean smart, boolean allowProbe) throws Exception {
        byte[] bytes = Base64.decode(jpeg, Base64.DEFAULT);
        Bitmap raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (raw == null) throw new IllegalArgumentException("游戏画面解码失败");
        Bitmap target = raw;
        try {
            if (raw.getWidth() < 900) {
                target = Bitmap.createScaledBitmap(raw, Math.round(raw.getWidth() * 1.5f),
                    Math.round(raw.getHeight() * 1.5f), false);
            }
            Scan scan = read(target);
            if (smart && (scan.uncertain || scan.text.isEmpty() && allowProbe)) {
                Scan retry = enhanced(target);
                if (!retry.text.isEmpty() && (scan.text.isEmpty() || !retry.uncertain
                        && retry.text.length() >= scan.text.length() * .8)) scan = retry;
            }
            if (smart && (scan.text.isEmpty() ? allowProbe : scan.uncertain) && !scan.bounds.isEmpty()) {
                Rect area = new Rect(scan.bounds);
                area.inset(-32, -24);
                if (area.intersect(0, 0, target.getWidth(), target.getHeight())
                        && area.width() * area.height() < .8 * target.getWidth() * target.getHeight()) {
                    Bitmap region = Bitmap.createBitmap(target, area.left, area.top, area.width(), area.height());
                    try {
                        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
                        if (region.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                            scan.crop = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP);
                        }
                    } finally {
                        region.recycle();
                    }
                }
            }
            return scan;
        } finally {
            if (target != raw) target.recycle();
            raw.recycle();
        }
    }
}
