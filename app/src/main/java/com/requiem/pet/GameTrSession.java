package com.requiem.pet;

import java.util.LinkedHashMap;
import java.util.Map;

/** Worker-owned, bounded. Never reuse a result across games. */
final class GameTrSession {
    private final Map<String, String> translations = new LinkedHashMap<String, String>(128, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> entry) {
            return size() > 128;
        }
    };
    private String game = "", candidate = "", lastText = "";
    private long firstSeen, nextProbe;
    private boolean pending;
    GameTrStore store;
    final GameTrScene scene=new GameTrScene();
    volatile int sceneSkips;
    final GameTrRegions regions = new GameTrRegions();
    volatile long delay = 400;
    volatile int checks, reads, hits, duplicates, visionCalls, textCalls, localCalls, responses;
    volatile long tokens, latency;
    long nextModel;
    private int stable;
    volatile long ocrMs;
    volatile int samples;
    static boolean complete(String text) {
        if(GameTrOfflineText.lookupUiTerm(text)!=null) return true;
        if(text.endsWith("!") || text.endsWith("?")) return true;
        return text.endsWith(".") && !text.endsWith("..")
            && !text.matches("(?is).*(?:\\b(?:mr|mrs|dr|ms|prof|etc|[a-z])|[0-9])\\.$");
    }
    String stats() {
        return "平均识别 "+(samples==0?"—":ocrMs/samples+" ms")+" · 本地检查 "+checks+" · OCR "+reads+" · 本地NMT "+localCalls+" · 视觉 "+visionCalls+" · 文本 "+textCalls+
            "\n缓存命中 "+hits+" · 去重 "+duplicates+" · 同屏过滤 "+sceneSkips+" · 平均请求 "+(responses==0?"—":latency/responses+" ms")+
            " · Token "+(tokens==0?"未报告":tokens)+"\n"+regions.description;
    }
    void pace(boolean writing, boolean same, boolean empty) {
        stable = same || empty ? stable+1 : 0;
        delay = writing ? 200 : empty && stable>=3 ? 3500 : stable>=3 ? 2000 : 400;
    }
    // Remove complete repeated rows only. Never cache a partial answer as a whole screen.
    String delta(String text) {
        if(game.isEmpty() || lastText.isEmpty() || text.equals(lastText)) return text;
        java.util.List<String> old = new java.util.ArrayList<>(java.util.Arrays.asList(lastText.split("\n")));
        StringBuilder fresh = new StringBuilder();
        for(String row:text.split("\n")) {
            if(old.remove(row)) continue;
            if(fresh.length()>0) fresh.append('\n');
            fresh.append(row);
        }
        return fresh.toString();
    }
    String regionKey(int w,int h) { return game.isEmpty() ? "" : "area:"+game+":"+Math.round(100f*w/h); }
    boolean pending() { return pending || scene.confirming(); }


    void select(String pkg) {
        if (game.equals(pkg)) return;
        game = pkg;
        scene.clear();
        regions.reset();
        stable=0;
        lastText = "";
        pending = false;
        nextProbe = 0;
    }

    boolean waitForText(String text, long now, boolean forced) {
        if (forced || text.isEmpty() || text.equals(lastText) || complete(text) || cached(text)!=null) {
            pending = false;
            return false;
        }
        if (!pending) {
            pending = true;
            firstSeen = now;
        } else if (candidate.equals(text) || now - firstSeen >= 900) {
            pending = false;
            return false;
        }
        candidate = text;
        return true;
    }

    boolean canProbe(long now) { return now >= nextProbe; }
    void probed(long now) { nextProbe = now + 15000; }
    boolean unchanged(String text) { return !text.isEmpty() && text.equals(lastText); }
    boolean unchangedOrNear(String text) {
        if (text.isEmpty()) return false;
        return text.equals(lastText) || (!lastText.isEmpty() && GameTrOfflineText.safeMatch(text, lastText));
    }
    String cached(String text) {
        if(game.isEmpty() || text.isEmpty()) return null;
        String key=game+"\n"+text;
        String found=translations.get(key);
        return found!=null || store==null ? found : store.translation(key);
    }
    String knownRows(String text) {
        if(!text.contains("\n")) return null;
        StringBuilder result=new StringBuilder();
        for(String line:text.split("\n")) {
            String zh=GameTrOfflineText.lookupUiTerm(line);
            if(zh==null) zh=cached(line);
            if(zh==null) return null;
            if(result.length()>0) result.append('\n');
            result.append(zh);
        }
        return result.toString();
    }

    String cachedOrNear(String text) {
        String exact = cached(text);
        if (exact != null || game.isEmpty() || text.isEmpty()) return exact;
        String prefix = game + "\n";
        for (Map.Entry<String, String> entry : translations.entrySet()) {
            String k = entry.getKey();
            if (!k.startsWith(prefix)) continue;
            if (GameTrOfflineText.safeMatch(text, k.substring(prefix.length()))) {
                return entry.getValue();
            }
        }
        return null;
    }
    void remember(String text, String translation) {
        remember(text,text,translation);
    }
    void remember(String text,String part,String translation) {
        if(!text.isEmpty()) lastText = text;
        if (!game.isEmpty() && !text.isEmpty() && !translation.isEmpty()) {
            String key=game+"\n"+part;
            translations.put(key, translation);
            if(store!=null && !part.isEmpty() && !translation.equals(store.translation(key))) store.saveTranslation(game,key,translation);
        }
    }

    static boolean matches(String captured, String current, boolean restricted) {
        return captured.equals(current) && (!restricted || !captured.isEmpty());
    }
}
