package com.requiem.pet;

import java.util.ArrayDeque;
import java.util.Locale;

/** Session-only source deduplication. A local read is often a subset of the full frame. */
final class GameTrScene {
    private final ArrayDeque<String> seen = new ArrayDeque<>();
    private ScreenChangePolicy.Signature anchor;
    private boolean visual;
    private String weak = "";

    boolean confirming() { return !weak.isEmpty(); }

    void clear() {
        seen.clear();
        anchor=null;
        visual=false;
        weak="";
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
        if(!uncertain || source.isEmpty() || repeated(source)) {
            weak="";
            return true;
        }
        String next=key(source);
        boolean confirmed=weak.equals(next);
        weak=next;
        return confirmed;
    }

    void accept(String source, boolean usedVision) {
        visual |= usedVision;
        weak="";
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
