package com.requiem.pet;

import java.util.*;

/** Sentence-aware pages, preserving all text and never splitting a UTF-16 surrogate pair. */
public final class BubblePages {
    public static List<String> split(String text, int maximum) {
        if (maximum < 1) throw new IllegalArgumentException("Invalid page size");
        List<String> result = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = text.offsetByCodePoints(start, Math.min(maximum, text.codePointCount(start, text.length())));
            int boundary = -1, lines = 0;
            for (int position = start; position < end;) {
                int cp = text.codePointAt(position); position += Character.charCount(cp);
                if (cp == '\n' && ++lines >= 4) { end = position; boundary = -1; break; }
                if ((cp == '\n' || cp == '。' || cp == '！' || cp == '？' || cp == '.' || cp == '!' || cp == '?')
                    && text.codePointCount(start, position) >= maximum / 2) boundary = position;
            }
            if (end < text.length() && boundary > start) end = boundary;
            result.add(text.substring(start, end)); start = end;
        }
        return result;
    }
    public static int requireSeconds(int seconds) {
        if (seconds < 1 || seconds > 300) throw new IllegalArgumentException("每段气泡时长需要在 1–300 秒之间");
        return seconds;
    }
}
