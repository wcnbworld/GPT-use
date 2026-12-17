package com.requiem.pet;

import android.content.*;
import org.json.*;
import java.util.*;

/** Persistent settings for GAME TR (full-screen game English auto-translation mode). */
final class GameTrSettings {
    static final String ENGINE_SMART = "smart";
    static final String ENGINE_LOCAL_OPUS = "opus";
    private final SharedPreferences prefs;
    private final String own;

    GameTrSettings(Context context) {
        prefs = context.getSharedPreferences("game-tr-settings", Context.MODE_PRIVATE);
        own = context.getPackageName();
    }

    String onlineMode() { return GameTrPolicy.onlineMode(prefs.getString("onlineMode","smart")); }
    boolean showSource() { return prefs.getBoolean("showSource",false); }
    boolean enabled() { return prefs.getBoolean("enabled", false); }
    private static String engineValue(String value) {
        if (ENGINE_LOCAL_OPUS.equals(value)) return ENGINE_LOCAL_OPUS;
        // Map legacy "vision" and "ocr" values cleanly to "smart".
        return ENGINE_SMART;
    }
    String engine() { return engineValue(prefs.getString("engine", ENGINE_SMART)); }
    int intervalSeconds() { return Math.max(1, Math.min(30, prefs.getInt("intervalSeconds", 2))); }
    int leaveSeconds() { return Math.max(1, Math.min(600, prefs.getInt("leaveSeconds", 15))); }
    boolean endSharing() { return prefs.getBoolean("endSharingOnExit", true); }
    Set<String> packages() { return new HashSet<>(prefs.getStringSet("packages", Collections.emptySet())); }

    JSONObject snapshot(String status, boolean active, boolean automatic, boolean captureReady, boolean screenShared, boolean screenshotReady) {
        return JsonData.object(
            "onlineMode",onlineMode(),
            "showSource",showSource(),
            "enabled", enabled(),
            "active", active,
            "automaticSession", automatic,
            "engine", engine(),
            "intervalSeconds", intervalSeconds(),
            "leaveSeconds", leaveSeconds(),
            "endSharingOnExit", endSharing(),
            "packages", new JSONArray(packages()),
            "status", status,
            "captureReady", captureReady,
            "screenShared", screenShared,
            "screenshotReady", screenshotReady
        );
    }

    void configure(JSONObject value) throws Exception {
        boolean enabled = value.optBoolean("enabled", false);
        String engine = engineValue(value.optString("engine", engine()));
        int interval = value.optInt("intervalSeconds", 2);
        if (interval < 1 || interval > 30) throw new IllegalArgumentException("检测间隔需要 1–30 秒");
        int leave = value.optInt("leaveSeconds", 15);
        if (leave < 1 || leave > 600) throw new IllegalArgumentException("离开后停止时间需要 1–600 秒");
        JSONArray apps = value.optJSONArray("packages");
        if (apps == null) apps = new JSONArray();
        if (apps.length() > 50) throw new IllegalArgumentException("最多选择 50 个应用");
        Set<String> selected = new HashSet<>();
        for (int i = 0; i < apps.length(); i++) {
            String pkg = apps.getString(i);
            if (!ForegroundContext.valid(pkg) || pkg.equals(own)) throw new IllegalArgumentException("应用选择无效");
            selected.add(pkg);
        }
        if (enabled && selected.isEmpty()) throw new IllegalArgumentException("开启自动触发时请至少选择一个应用");
        boolean endSharing = value.has("endSharingOnExit") ? value.optBoolean("endSharingOnExit") : endSharing();
        if (!prefs.edit()
            .putString("onlineMode",GameTrPolicy.onlineMode(value.optString("onlineMode",onlineMode())))
            .putBoolean("showSource",value.optBoolean("showSource",showSource()))
            .putBoolean("enabled", enabled)
            .putString("engine", engine)
            .putInt("intervalSeconds", interval)
            .putInt("leaveSeconds", leave)
            .putBoolean("endSharingOnExit", endSharing)
            .putStringSet("packages", selected)
            .commit()) {
            throw new IllegalArgumentException("GAME TR 设置保存失败");
        }
    }
}
