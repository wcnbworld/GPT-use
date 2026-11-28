package com.requiem.pet;

/** Stable pack IDs. Q keeps legacy keys, so upgrading never relocates or deletes old frames. */
final class Appearance {
    static boolean valid(String pack) { return "q".equals(pack) || "normal".equals(pack); }
    static String normalize(String pack) { return "normal".equals(pack) ? "normal" : "q"; }
    static String toggle(String pack) { return "q".equals(normalize(pack)) ? "normal" : "q"; }
    static String name(String pack) { return "normal".equals(pack) ? "正常版" : "Q 版"; }
    static String key(String pack, String action) {
        if (!valid(pack) || !ActionRules.validId(action))
            throw new IllegalArgumentException("形象或动作无效");
        return "q".equals(pack) ? action : "normal:" + action;
    }
    static float height(int size, String pack) { return size * ("normal".equals(pack) ? 1.65f : 1.1f); }
}
