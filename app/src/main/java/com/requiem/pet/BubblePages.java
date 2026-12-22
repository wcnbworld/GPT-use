package com.requiem.pet;

import java.util.*;

/** Sentence-aware pages, preserving all text, quotes, ellipses, and UTF-16 surrogate pairs. */
public final class BubblePages {
    private static final String SENTENCE_END = "\n。！？.!?";
    private static final String CLAUSE_END = "；;：:，,、";
    private static final String CLOSING_MARKS = "”’」』》）】〉\"')]";

    public static List<String> split(String text, int maximum) {
        if (maximum < 1) throw new IllegalArgumentException("Invalid page size");
        List<String> result = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = text.offsetByCodePoints(start, Math.min(maximum, text.codePointCount(start, text.length())));
            int sentenceBoundary = -1, clauseBoundary = -1, lines = 0;
            for (int position = start; position < end;) {
                int cp = text.codePointAt(position);
                int next = position + Character.charCount(cp);
                if (cp == '\n' && ++lines >= 4) {
                    end = next;
                    sentenceBoundary = -1;
                    clauseBoundary = -1;
                    break;
                }
                if (isBoundary(cp, text, position, next, end, SENTENCE_END)) {
                    int candidate = consumeClosing(text, next, end);
                    if (text.codePointCount(start, candidate) <= maximum
                        && text.codePointCount(start, position) >= maximum / 2) {
                        sentenceBoundary = candidate;
                    }
                } else if (isBoundary(cp, text, position, next, end, CLAUSE_END)) {
                    if (text.codePointCount(start, position) >= maximum / 2) {
                        clauseBoundary = next;
                    }
                }
                position = next;
            }
            if (end < text.length()) {
                if (sentenceBoundary > start) end = sentenceBoundary;
                else if (clauseBoundary > start) end = clauseBoundary;
            }
            result.add(text.substring(start, end));
            start = end;
        }
        return result;
    }

    private static boolean isBoundary(int cp, String text, int pos, int next, int limit, String marks) {
        if (cp > 0xFFFF || marks.indexOf(cp) < 0) return false;
        // Keep ellipses together so we never split between dots.
        if (cp == '.') {
            boolean prevDot = pos > 0 && text.charAt(pos - 1) == '.';
            boolean nextDot = next < text.length() && text.charAt(next) == '.';
            if (prevDot || nextDot) return false;
            // Avoid splitting decimals or abbreviations like 1.5 / Mr.X
            boolean insideNumber = pos > 0 && next < text.length()
                && Character.isDigit(text.charAt(pos - 1)) && Character.isDigit(text.charAt(next));
            if (insideNumber) return false;
        }
        if ((cp == ',' || cp == ':' || cp == '，' || cp == '：')
            && pos > 0 && next < text.length()
            && Character.isDigit(text.charAt(pos - 1)) && Character.isDigit(text.charAt(next))) {
            return false;
        }
        return next <= limit;
    }

    private static int consumeClosing(String text, int next, int limit) {
        int pos = next;
        while (pos < limit) {
            int cp = text.codePointAt(pos);
            if (cp > 0xFFFF || CLOSING_MARKS.indexOf(cp) < 0) break;
            pos += Character.charCount(cp);
        }
        return pos;
    }

    public static int requireSeconds(int seconds) {
        if (seconds < 1 || seconds > 300) throw new IllegalArgumentException("每段气泡时长需要在 1–300 秒之间");
        return seconds;
    }
}
