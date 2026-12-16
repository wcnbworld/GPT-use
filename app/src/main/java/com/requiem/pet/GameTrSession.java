package com.requiem.pet;

import java.util.LinkedHashMap;
import java.util.Map;

/** Worker-owned, bounded and memory-only. Never reuse a result across games. */
final class GameTrSession {
    private final Map<String, String> translations = new LinkedHashMap<String, String>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> entry) {
            return size() > 64;
        }
    };
    private String game = "", candidate = "", lastText = "";
    private long firstSeen, nextProbe;
    private boolean pending;

    void select(String pkg) {
        if (game.equals(pkg)) return;
        game = pkg;
        lastText = "";
        pending = false;
        nextProbe = 0;
    }

    boolean waitForText(String text, long now, boolean forced) {
        if (forced || text.isEmpty() || text.equals(lastText)) {
            pending = false;
            return false;
        }
        if (!pending) {
            pending = true;
            firstSeen = now;
        } else if (candidate.equals(text) || now - firstSeen >= 1800) {
            pending = false;
            return false;
        }
        candidate = text;
        return true;
    }

    boolean canProbe(long now) { return now >= nextProbe; }
    void probed(long now) { nextProbe = now + 15000; }
    boolean unchanged(String text) { return !text.isEmpty() && text.equals(lastText); }
    String cached(String text) { return game.isEmpty() ? null : translations.get(game + "\n" + text); }
    void remember(String text, String translation) {
        lastText = text;
        if (!game.isEmpty() && !text.isEmpty() && !translation.isEmpty()) {
            translations.put(game + "\n" + text, translation);
        }
    }

    static boolean matches(String captured, String current, boolean restricted) {
        return captured.equals(current) && (!restricted || !captured.isEmpty());
    }
}
