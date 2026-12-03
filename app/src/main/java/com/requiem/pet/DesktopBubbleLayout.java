package com.requiem.pet;

/** Frame coordinates refer to the physical screen, including the system bars. */
final class DesktopBubbleLayout {
    record Frame(int x, int y, int width, int height) {}

    static Frame frame(int width, int height, int safeLeft, int safeRight, int safeBottom) {
        int side = Math.round(width * .04f);
        int left = Math.max(side, safeLeft);
        int right = Math.max(side, safeRight);
        int bottom = Math.max(Math.round(height * .135f), safeBottom);
        int frameHeight = Math.min(Math.round(height * .13f), Math.max(1,height-bottom));
        return new Frame(left,Math.max(0,height-bottom-frameHeight),Math.max(1,width-left-right),Math.max(1,frameHeight));
    }

    static boolean isHome(String expected, String actual, boolean focused,
                          boolean active, boolean appWindow, String windowClass) {
        if (expected.isEmpty() || !expected.equals(actual) || !focused || !active || !appWindow) return false;
        String type = windowClass.toLowerCase(java.util.Locale.ROOT);
        return !type.contains("recent") && !type.contains("overview") && !type.contains("applist")
            && !type.contains("appdrawer") && !type.contains("allapps");
    }
}
