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
        final java.util.List<Rect> lines=new java.util.ArrayList<>();
        void map(Rect area,int scale) {
            for(Rect r:lines) {
                r.set(area.left+r.left/scale,area.top+r.top/scale,
                    area.left+(r.right+scale-1)/scale,area.top+(r.bottom+scale-1)/scale);
            }
        }

        Scan(Text result) {
            text = GameTrPolicy.extractEnglishLines(result.getText());
            for (Text.TextBlock block : result.getTextBlocks()) {
                for (Text.Line line : block.getLines()) {
                    if (!line.getText().matches(".*[A-Za-z]{2,}.*")) continue;
                    if (line.getBoundingBox() == null) continue;
                    bounds.union(line.getBoundingBox());
                    if(!GameTrPolicy.extractEnglishLines(line.getText()).isEmpty())
                        lines.add(new Rect(line.getBoundingBox()));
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
                        Scan result=recognize(local,smart,allowProbe,session,area);
                        if(!result.text.isEmpty() && !session.regions.missing(result.lines,area)) {
                            session.regions.update(session,result.lines,now,false);
                            return result;
                        }
                    } finally { local.recycle(); }
                }
            }
            Scan result=recognize(raw,smart,allowProbe,session,new Rect(0,0,raw.getWidth(),raw.getHeight()));
            if(smart) session.regions.update(session,result.lines,now,true);
            return result;
        } finally { raw.recycle(); }
    }

    private static Scan recognize(Bitmap raw,boolean smart,boolean allowProbe,GameTrSession session,Rect box) throws Exception {
        Bitmap target=raw;
        int scale=raw.getWidth()<550?3:raw.getWidth()<1100?2:1;
        while(scale>1 && (long)raw.getWidth()*raw.getHeight()*scale*scale>3500000) scale--;
        try {
            if(scale>1) target=Bitmap.createScaledBitmap(raw,raw.getWidth()*scale,raw.getHeight()*scale,true);
            session.reads++;
            Scan scan = read(target);
            if (smart && (scan.uncertain || scan.text.isEmpty() && allowProbe)) {
                session.reads++;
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
            scan.map(box,scale);
            return scan;
        } finally {
            if (target != raw) target.recycle();
        }
    }
}
