package com.requiem.pet;

final class DesktopPetVisibility {
    private DesktopPetVisibility() {}
    static boolean show(boolean enabled, boolean interactive, boolean locked,
            boolean ownActivity, boolean verifiedHomeWindow, boolean recents) {
        return enabled && interactive && !locked && !ownActivity && verifiedHomeWindow && !recents;
    }
    static boolean recents(CharSequence label) {
        String text = label == null ? "" : label.toString().toLowerCase(java.util.Locale.ROOT);
        return text.contains("recents") || text.contains("overview") || text.contains("最近任务") || text.contains("最近使用");
    }
}
