package com.requiem.pet;

/** Small in-memory visual signatures. Ignored captures never replace the analysed references. */
public final class ScreenChangePolicy {
    public static final int COLUMNS = 32, ROWS = 48;
    public static final int MASKED = -1;
    public static final class Signature {
        final int width, height;
        final int[] colors;
        public Signature(int width, int height, int[] colors) {
            if (width <= 0 || height <= 0 || colors.length != COLUMNS * ROWS) throw new IllegalArgumentException("Invalid signature");
            this.width = width; this.height = height; this.colors = colors.clone();
        }
    }
    private final java.util.ArrayDeque<Signature> recent = new java.util.ArrayDeque<>();
    public boolean needsAnalysis(Signature current) {
        if (current == null) return false;
        for (Signature analysed : recent) if (!different(analysed, current)) return false;
        return true;
    }
    public static boolean different(Signature analysed, Signature current) {
        if (analysed == null || current == null) return true;
        if (current.width != analysed.width || current.height != analysed.height) return true;
        int compared = 0, changed = 0;
        long totalDifference = 0;
        // Status icons/clock and the navigation strip do not make a new conversation topic.
        for (int row = 3; row < ROWS - 2; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                int index = row * COLUMNS + col;
                int before = analysed.colors[index], after = current.colors[index];
                // Ignore the pet/bubble in either capture, including movement and disappearance.
                if (before == MASKED || after == MASKED) continue;
                int difference = (Math.abs(((before >> 16) & 255) - ((after >> 16) & 255))
                    + Math.abs(((before >> 8) & 255) - ((after >> 8) & 255))
                    + Math.abs((before & 255) - (after & 255))) / 3;
                compared++; totalDifference += difference;
                if (difference >= 18) changed++;
            }
        }
        return compared > 0 && (changed * 100 >= compared * 6 || totalDifference >= compared * 6L);
    }
    public void observed(Signature signature) {
        if (signature == null) return;
        recent.removeIf(previous -> !different(previous, signature));
        recent.addLast(signature);
        while (recent.size() > 24) recent.removeFirst();
    }
    public static boolean blank(Signature signature) {
        if (signature == null) return true;
        int counted = 0, dark = 0;
        for (int row = 3; row < ROWS - 2; row++) for (int col = 0; col < COLUMNS; col++) {
            int color = signature.colors[row * COLUMNS + col]; if (color == MASKED) continue;
            counted++;
            if (((color >> 16) & 255) <= 12 && ((color >> 8) & 255) <= 12 && (color & 255) <= 12) dark++;
        }
        return counted > 0 && dark * 100 >= counted * 98;
    }
    public void reset() { recent.clear(); }
}
