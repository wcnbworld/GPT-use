package com.requiem.pet;

import android.graphics.*;
import android.util.Base64;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.concurrent.TimeUnit;

/** Offline ML Kit OCR helper for GAME TR standard mode (zero API cost when no English is present). */
final class GameTrOcr {
    private static volatile TextRecognizer recognizer;

    private static synchronized TextRecognizer client() {
        if (recognizer == null) {
            recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        }
        return recognizer;
    }

    static final class Scan {
        final String text;
        final Rect bounds = new Rect();
        boolean uncertain;
        int centerX, centerY, tolerance;
        String crop;
        final java.util.List<Rect> lines=new java.util.ArrayList<>();
        void map(Rect area,int scale) {
            centerX=area.left+bounds.centerX()/scale;
            centerY=area.top+bounds.centerY()/scale;
            tolerance=Math.max(12,Math.min(48,bounds.height()/scale/2));
            for(Rect r:lines) {
                r.set(area.left+r.left/scale,area.top+r.top/scale,
                    area.left+(r.right+scale-1)/scale,area.top+(r.bottom+scale-1)/scale);
            }
        }

        Scan(Text result) {
            java.util.List<java.util.List<GameTrTextLayout.Line>> blocks = new java.util.ArrayList<>();
            for (Text.TextBlock block : result.getTextBlocks()) {
                java.util.List<GameTrTextLayout.Line> blockLines = new java.util.ArrayList<>();
                for (Text.Line line : block.getLines()) {
                    String rawLine = line.getText();
                    if (rawLine == null || !rawLine.matches(".*[A-Za-z].*")) continue;
                    if(GameTrTextLayout.hud(rawLine)) continue;
                    Rect box = line.getBoundingBox();
                    if (box == null) continue;
                    blockLines.add(new GameTrTextLayout.Line(rawLine, box.left, box.top, box.right, box.bottom));
                    if (!rawLine.matches(".*[A-Za-z]{2,}.*")) continue;
                    bounds.union(box);
                    if (!GameTrPolicy.extractEnglishLines(rawLine).isEmpty()) {
                        lines.add(new Rect(box));
                        float confidence = line.getConfidence();
                        if (confidence > 0 && confidence < .68f) uncertain = true;
                    }
                }
                if (!blockLines.isEmpty()) blocks.add(blockLines);
            }
            String merged = result.getTextBlocks().isEmpty() ? GameTrTextLayout.mergePlainText(result.getText()) : GameTrTextLayout.mergeBlocks(blocks);
            text = GameTrPolicy.extractEnglishLines(merged);
        }
    }

    private static Scan read(Bitmap bitmap) throws Exception {
        return new Scan(Tasks.await(client().process(InputImage.fromBitmap(bitmap, 0)), 4, TimeUnit.SECONDS));
    }

    // Horizontally squeeze wide-tracked pixel fonts with nearest-neighbor sampling to preserve sharp W/H strokes.
    private static Scan pixelSqueeze(Bitmap source) throws Exception {
        final float ratioX = 0.78f;
        int w = source.getWidth(), h = source.getHeight();
        int squeezedW = Math.max(1, Math.round(w * ratioX));
        Bitmap squeezed = Bitmap.createScaledBitmap(source, squeezedW, h, false);
        try {
            Scan scan = read(squeezed);
            float invX = (float) w / (float) squeezedW;
            if (!scan.bounds.isEmpty()) {
                scan.bounds.left = Math.max(0, Math.min(w, Math.round(scan.bounds.left * invX)));
                scan.bounds.right = Math.max(scan.bounds.left + 1, Math.min(w, Math.round(scan.bounds.right * invX)));
            }
            for (Rect r : scan.lines) {
                r.left = Math.max(0, Math.min(w, Math.round(r.left * invX)));
                r.right = Math.max(r.left + 1, Math.min(w, Math.round(r.right * invX)));
            }
            return scan;
        } finally {
            if (squeezed != source) squeezed.recycle();
        }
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
                        if(mean<98) value=255-value;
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

    static Scan scan(String jpeg, boolean smart, boolean allowProbe, GameTrSession session,
                     long now, boolean forced, android.util.DisplayMetrics display) throws Exception {
        return scan(jpeg, smart, false, allowProbe, "smart", session, now, forced, display);
    }

    static Scan scan(String jpeg, boolean smart, boolean offline, boolean allowProbe, String mode, GameTrSession session,
                     long now, boolean forced, android.util.DisplayMetrics display) throws Exception {
        byte[] bytes=Base64.decode(jpeg,Base64.DEFAULT);
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inMutable=smart;
        Bitmap raw=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        if(raw==null) throw new IllegalArgumentException("游戏画面解码失败");
        try {
            if(smart) {
                Canvas canvas=new Canvas(raw);
                canvas.scale((float)raw.getWidth()/display.widthPixels,(float)raw.getHeight()/display.heightPixels);
                int[] masks=PetService.captureMasks();
                Paint paint=new Paint();
                for(int i=0;i+3<masks.length;i+=4) canvas.drawRect(masks[i],masks[i+1],masks[i+2],masks[i+3],paint);
                Rect area=session.regions.search(session,raw,now,forced);
                if(area!=null) {
                    if(!session.pending() && session.regions.stable(raw,area)) return null;
                    Bitmap local=Bitmap.createBitmap(raw,area.left,area.top,area.width(),area.height());
                    try {
                        Scan result=recognize(local,smart,offline,allowProbe,mode,session,area);
                        if(!result.text.isEmpty() && !session.regions.missing(result.lines,area)) {
                            session.regions.update(session,result.lines,now,false);
                            return result;
                        }
                    } finally { local.recycle(); }
                }
            }
            Scan result=recognize(raw,smart,offline,allowProbe,mode,session,new Rect(0,0,raw.getWidth(),raw.getHeight()));
            if(smart) session.regions.update(session,result.lines,now,true);
            return result;
        } finally { raw.recycle(); }
    }

    private static boolean isLowContrast(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int stepX = Math.max(1, w / 24), stepY = Math.max(1, h / 16);
        int minL = 255, maxL = 0;
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int c = b.getPixel(x, y);
                int l = (3 * Color.red(c) + 6 * Color.green(c) + Color.blue(c)) / 10;
                if (l < minL) minL = l;
                if (l > maxL) maxL = l;
            }
        }
        return (maxL - minL) < 96;
    }

    private static Bitmap stretchContrast(Bitmap source) {
        int w = source.getWidth(), h = source.getHeight();
        int[] pixels = new int[w * h];
        source.getPixels(pixels, 0, w, 0, 0, w, h);
        int minL = 255, maxL = 0;
        int step = Math.max(1, pixels.length / 4096);
        for (int i = 0; i < pixels.length; i += step) {
            int c = pixels[i];
            int l = (3 * Color.red(c) + 6 * Color.green(c) + Color.blue(c)) / 10;
            if (l < minL) minL = l;
            if (l > maxL) maxL = l;
        }
        int span = Math.max(1, maxL - minL);
        if (span >= 180) return null;
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i];
            int l = (3 * Color.red(c) + 6 * Color.green(c) + Color.blue(c)) / 10;
            int v = Math.max(0, Math.min(255, ((l - minL) * 255) / span));
            pixels[i] = Color.rgb(v, v, v);
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(pixels, 0, w, 0, 0, w, h);
        return out;
    }

    private static Scan recognize(Bitmap raw,boolean smart,boolean offline,boolean allowProbe,String mode,GameTrSession session,Rect box) throws Exception {
        Bitmap target=raw;
        Bitmap stretched=null;
        boolean smallRegion = raw.getWidth() < 480 || raw.getHeight() < 120;
        int scale=raw.getWidth()<550?3:raw.getWidth()<1100?2:1;
        while(scale>1 && (long)raw.getWidth()*raw.getHeight()*scale*scale>3500000) scale--;
        try {
            if(scale>1) {
                // Use sharp nearest-neighbor scaling for small/pixel offline regions to preserve crisp glyphs.
                boolean smooth = !(offline && smallRegion);
                target=Bitmap.createScaledBitmap(raw,raw.getWidth()*scale,raw.getHeight()*scale,smooth);
            }
            if (offline && (smallRegion || isLowContrast(target))) {
                stretched = stretchContrast(target);
            }
            session.reads++;
            Scan scan = read(stretched != null ? stretched : target);
            if (smart && (scan.uncertain || scan.text.isEmpty() && (allowProbe || offline))) {
                session.reads++;
                Scan retry = stretched!=null ? read(target) : enhanced(target);
                if (!retry.text.isEmpty() && (scan.text.isEmpty() || !retry.uncertain
                        && retry.text.length() >= scan.text.length() * .8)) scan = retry;
            }
            if (offline && !scan.text.isEmpty() && (scan.uncertain || GameTrOfflineText.needsPixelRetry(scan.text))) {
                session.reads++;
                Scan squeezed = pixelSqueeze(target);
                if (!squeezed.text.isEmpty()
                        && GameTrOfflineText.readabilityScore(squeezed.text) > GameTrOfflineText.readabilityScore(scan.text)) {
                    scan = squeezed;
                }
            }
            if (!offline && !"text".equals(mode) && ("quality".equals(mode) && allowProbe || scan.uncertain && !scan.text.isEmpty()) && !scan.bounds.isEmpty()) {
                Rect area = new Rect(scan.bounds);
                area.inset(-32, -24);
                if (area.intersect(0, 0, target.getWidth(), target.getHeight())
                        && area.width() * area.height() < .8 * target.getWidth() * target.getHeight()) {
                    Bitmap region = Bitmap.createBitmap(target, area.left, area.top, area.width(), area.height());
                    try {
                        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
                        int edge=Math.max(region.getWidth(),region.getHeight());
                        float ratio=Math.min(1f,Math.max(1f/scale,960f/edge));
                        Bitmap upload=ratio==1f?region:Bitmap.createScaledBitmap(region,Math.max(1,Math.round(region.getWidth()*ratio)),Math.max(1,Math.round(region.getHeight()*ratio)),true);
                        boolean encoded;
                        try { encoded=upload.compress(Bitmap.CompressFormat.JPEG,78,output); }
                        finally { if(upload!=region) upload.recycle(); }
                        if (encoded) {
                            scan.crop = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP);
                        }
                    } finally {
                        region.recycle();
                    }
                }
            }
            scan.map(box,scale);
            return scan;
        } finally {
            if (stretched != null) stretched.recycle();
            if (target != raw) target.recycle();
        }
    }
}
