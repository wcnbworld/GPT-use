package com.requiem.pet;

import java.util.ArrayDeque;
import java.util.Locale;

/** Session-only source deduplication. A local read is often a subset of the full frame. */
final class GameTrScene {
    private final ArrayDeque<String> seen = new ArrayDeque<>();
    private ScreenChangePolicy.Signature anchor;
    private boolean visual;
    private String weak = "", older = "";
    private int lastX, lastY;
    private long lastTime;

    boolean confirming() { return !weak.isEmpty(); }

    void clear() {
        seen.clear();
        anchor=null;
        visual=false;
        weak=older="";
    }

    void observe(ScreenChangePolicy.Signature frame) {
        if(ScreenChangePolicy.different(anchor,frame)) {
            // Moving backgrounds must not cancel confirmation of a stable subtitle.
            seen.clear();
            visual=false;
            anchor=frame;
        }
    }

    boolean allowEmptyProbe() { return !visual && seen.isEmpty(); }

    private static String key(String source) {
        return source.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ")
            .replaceAll("[.!?]+$","").trim();
    }

    boolean repeated(String source) {
        if(source.isEmpty()) return false;
        String whole=key(source);
        if(seen.contains(whole)) return true;
        for(String row:source.split("\\n")) {
            String line=key(row);
            if(line.isEmpty()) return false;
            boolean found=false;
            for(String previous:seen) {
                if(previous.equals(line) || GameTrOfflineText.safeMatch(previous,line)) {
                    found=true;
                    break;
                }
            }
            if(!found) return false;
        }
        return true;
    }

    // Low-confidence OCR can alternate on consecutive reads even with sentence punctuation.
    boolean confirmWeak(String source, boolean uncertain) {
        return confirmWeak(source,uncertain,0,0,0,0);
    }

    boolean confirmWeak(String source,boolean uncertain,int x,int y,int tolerance,long now) {
        if(!uncertain || source.isEmpty() || repeated(source)) {
            weak=older="";
            return true;
        }
        if(now-lastTime>1500 || Math.abs(x-lastX)>tolerance || Math.abs(y-lastY)>tolerance) {
            weak=older="";
        }
        String next=key(source);
        // Require the current frame to agree with one of the previous two.
        // Do not vote across changes to amounts or sign, or substitute an older subtitle.
        boolean confirmed=next.equals(weak) || next.equals(older) &&
            weak.replaceAll("[^0-9+%.-]","").equals(next.replaceAll("[^0-9+%.-]",""));
        older=weak;
        weak=next;
        lastX=x;
        lastY=y;
        lastTime=now;
        return confirmed;
    }

    void accept(String source, boolean usedVision) {
        visual |= usedVision;
        weak=older="";
        if(source.isEmpty()) return;
        add(key(source));
        for(String row:source.split("\\n")) add(key(row));
    }

    private void add(String value) {
        if(value.isEmpty() || seen.contains(value)) return;
        seen.addLast(value);
        if(seen.size()>48) seen.removeFirst();
    }
}
