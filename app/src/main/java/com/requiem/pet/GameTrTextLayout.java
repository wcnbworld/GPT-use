package com.requiem.pet;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/** Pure-Java OCR line and paragraph merger to avoid translating wrapped English sentences line by line. */
final class GameTrTextLayout {
    private static final Pattern END_PUNCT = Pattern.compile("[.!?。！？:：;；][\"'”’)\\]]*$");
    private static final Pattern LIST_OR_SPEAKER = Pattern.compile(
        "^(?:[-•*·>+]|\\d+[.)、]|[A-Za-z][A-Za-z0-9 _'-]{0,20}:\\s+).*"
    );
    private static final Pattern UI_BUTTON = Pattern.compile(
        "^[A-Z][A-Za-z0-9'/-]{0,14}(?:\\s+[A-Z][A-Za-z0-9'/-]{0,14}){0,1}$"
    );
    private static final Pattern HYPHEN_WRAP = Pattern.compile("[A-Za-z]{2,}-$");
    private static final Pattern STARTS_LETTER = Pattern.compile("^[a-z].*");
    private static final Pattern HAS_ALPHA = Pattern.compile(".*[A-Za-z].*");

    static final class Line {
        final String text;
        final int left, top, right, bottom;

        Line(String text, int left, int top, int right, int bottom) {
            this.text = clean(text);
            this.left = left;
            this.top = top;
            this.right = Math.max(left + 1, right);
            this.bottom = Math.max(top + 1, bottom);
        }

        int width() { return right - left; }
        int height() { return bottom - top; }
        int centerY() { return (top + bottom) / 2; }
    }

    private GameTrTextLayout() {}

    static String mergeBlocks(List<List<Line>> blocks) {
        if (blocks == null || blocks.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (List<Line> rawBlock : blocks) {
            if (rawBlock == null || rawBlock.isEmpty()) continue;
            List<Line> lines = new ArrayList<>();
            for (Line line : rawBlock) {
                if (line != null && !line.text.isEmpty() && HAS_ALPHA.matcher(line.text).matches()) {
                    lines.add(line);
                }
            }
            if (lines.isEmpty()) continue;
            lines.sort(Comparator.comparingInt((Line l) -> l.top).thenComparingInt(l -> l.left));
            List<Line> ordered = sortReadingOrder(lines);

            StringBuilder para = new StringBuilder();
            Line prev = null;
            String prevText = "";
            for (Line curr : ordered) {
                if (prev == null) {
                    para.append(curr.text);
                    prev = curr;
                    prevText = curr.text;
                    continue;
                }
                JoinMode mode = decideJoin(prev, prevText, curr);
                if (mode == JoinMode.HYPHEN) {
                    para.setLength(para.length() - 1);
                    para.append(curr.text);
                    prevText = curr.text;
                } else if (mode == JoinMode.SPACE) {
                    para.append(' ').append(curr.text);
                    prevText = curr.text;
                } else {
                    para.append('\n').append(curr.text);
                    prevText = curr.text;
                }
                prev = curr;
            }
            if (para.length() > 0) {
                if (out.length() > 0) out.append('\n');
                out.append(para);
            }
        }
        return out.toString().trim();
    }

    /** Fallback line merger when bounding boxes are unavailable (e.g. plain multi-line OCR text). */
    static String mergePlainText(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String[] rawLines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        StringBuilder out = new StringBuilder();
        String prev = null;
        for (String raw : rawLines) {
            String curr = clean(raw);
            if (curr.isEmpty()) {
                if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') out.append('\n');
                prev = null;
                continue;
            }
            if (prev == null) {
                out.append(curr);
                prev = curr;
                continue;
            }
            if (shouldDeHyphenate(prev, curr)) {
                out.setLength(out.length() - 1);
                out.append(curr);
            } else if (shouldMergePlain(prev, curr)) {
                out.append(' ').append(curr);
            } else {
                out.append('\n').append(curr);
            }
            prev = curr;
        }
        return out.toString().trim();
    }

    private enum JoinMode { NEWLINE, SPACE, HYPHEN }

    private static List<Line> sortReadingOrder(List<Line> lines) {
        List<Line> result = new ArrayList<>(lines);
        result.sort((a, b) -> {
            int minH = Math.max(1, Math.min(a.height(), b.height()));
            int overlap = Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top);
            if (overlap >= minH * 0.5f || Math.abs(a.centerY() - b.centerY()) <= minH * 0.4f) {
                return Integer.compare(a.left, b.left);
            }
            return Integer.compare(a.top, b.top);
        });
        return result;
    }

    private static JoinMode decideJoin(Line prev, String prevText, Line curr) {
        int minH = Math.max(1, Math.min(prev.height(), curr.height()));
        int maxH = Math.max(1, Math.max(prev.height(), curr.height()));
        float sizeRatio = (float) minH / maxH;
        if (sizeRatio < 0.60f) return JoinMode.NEWLINE;

        int vOverlap = Math.min(prev.bottom, curr.bottom) - Math.max(prev.top, curr.top);
        boolean sameRow = vOverlap >= minH * 0.5f || Math.abs(prev.centerY() - curr.centerY()) <= minH * 0.4f;
        if (sameRow) {
            int hGap = curr.left - prev.right;
            if (hGap >= -minH && hGap <= maxH * 2.5f) {
                return shouldDeHyphenate(prevText, curr.text) ? JoinMode.HYPHEN : JoinMode.SPACE;
            }
            return JoinMode.NEWLINE;
        }

        int vGap = curr.top - prev.bottom;
        if (vGap < -minH * 0.5f || vGap > maxH * 1.15f) return JoinMode.NEWLINE;

        boolean hOverlaps = Math.min(prev.right, curr.right) > Math.max(prev.left, curr.left);
        int leftDiff = Math.abs(curr.left - prev.left);
        int centerDiff = Math.abs((curr.left + curr.right) / 2 - (prev.left + prev.right) / 2);
        boolean aligned = hOverlaps || leftDiff <= maxH * 2.2f || centerDiff <= maxH * 2.2f;
        if (!aligned) return JoinMode.NEWLINE;

        if (LIST_OR_SPEAKER.matcher(curr.text).matches()) return JoinMode.NEWLINE;
        if (shouldDeHyphenate(prevText, curr.text)) return JoinMode.HYPHEN;

        boolean prevEndsSentence = END_PUNCT.matcher(prevText).find();
        if (prevEndsSentence) {
            int prevWords = wordCount(prevText);
            if (prevWords <= 3 && !prevText.endsWith(".")) return JoinMode.NEWLINE;
            if (vGap > maxH * 0.65f) return JoinMode.NEWLINE;
            return JoinMode.SPACE;
        }

        if (isStandaloneButton(prevText) && isStandaloneButton(curr.text)) {
            return JoinMode.NEWLINE;
        }
        return JoinMode.SPACE;
    }

    private static boolean shouldDeHyphenate(String prev, String curr) {
        return HYPHEN_WRAP.matcher(prev).find() && STARTS_LETTER.matcher(curr).matches();
    }

    private static boolean shouldMergePlain(String prev, String curr) {
        if (LIST_OR_SPEAKER.matcher(curr).matches()) return false;
        if (END_PUNCT.matcher(prev).find()) return false;
        if (isStandaloneButton(prev) && isStandaloneButton(curr)) return false;
        return true;
    }

    private static boolean isStandaloneButton(String text) {
        if (wordCount(text) > 2) return false;
        return UI_BUTTON.matcher(text).matches();
    }

    private static int wordCount(String s) {
        String t = s.trim();
        if (t.isEmpty()) return 0;
        return t.split("\\s+").length;
    }

    private static String clean(String text) {
        if (text == null) return "";
        return text.trim().replaceAll("\\s+", " ");
    }
}
