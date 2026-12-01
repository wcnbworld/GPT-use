package com.requiem.pet;

/** Page selection shared by wallpaper offsets and accessibility page indicators. */
final class WallpaperPagePolicy {
    private WallpaperPagePolicy() {}

    private static final java.util.regex.Pattern PAGE = java.util.regex.Pattern.compile(
            "第\\s*(\\d+)\\s*[页屏].*?共\\s*(\\d+)\\s*[页屏]|page\\s*(\\d+)\\s*(?:of|/)\\s*(\\d+)",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern FRACTION = java.util.regex.Pattern.compile("^(\\d+)\\s*/\\s*(\\d+)$");

    static float pageRatio(CharSequence label) {
        if (label == null || label.length() > 80) return -1f;
        String text = label.toString().trim();
        java.util.regex.Matcher match = PAGE.matcher(text);
        int group = 1;
        if (match.find()) {
            if (match.group(1) == null) group = 3;
        } else {
            match = FRACTION.matcher(text);
            if (!match.matches()) return -1f;
        }
        try {
            int page = Integer.parseInt(match.group(group));
            int count = Integer.parseInt(match.group(group + 1));
            return count > 1 && page >= 1 && page <= count ? (float)(page - 1) / (count - 1) : -1f;
        } catch (NumberFormatException ignored) { return -1f; }
    }

    static boolean validRatio(float ratio) {
        return !Float.isNaN(ratio) && ratio >= 0f && ratio <= 1f;
    }

    static float alpha(String mode, float ratio) {
        if ("all".equals(mode)) return 1f;
        if (!validRatio(ratio)) return 0f;
        if ("left".equals(mode)) return smoothstep(0.45f, 0.08f, ratio);
        return smoothstep(0.55f, 0.92f, ratio);
    }

    private static float smoothstep(float start, float end, float x) {
        float t = Math.max(0f, Math.min(1f, (x - start) / (end - start)));
        return t * t * (3f - 2f * t);
    }
}
