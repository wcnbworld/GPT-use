package com.requiem.pet;

import android.text.StaticLayout;
import android.text.TextPaint;
import java.util.*;

/** Measure real wrapped lines so larger fonts never hide the end of a page. */
final class BubbleLayout {
    static List<String> pages(String text, TextPaint paint, int width, int lines) {
        List<String> result = new ArrayList<>();
        for (String sentence : BubblePages.split(text, 100)) {
            int start = 0;
            while (start < sentence.length()) {
                int low = 1, high = sentence.codePointCount(start, sentence.length()), fit = 1;
                while (low <= high) {
                    int mid = (low + high) / 2, end = sentence.offsetByCodePoints(start, mid);
                    StaticLayout layout = StaticLayout.Builder.obtain(sentence, start, end, paint, Math.max(1, width)).setIncludePad(true).build();
                    if (layout.getLineCount() <= lines) { fit = mid; low = mid + 1; } else high = mid - 1;
                }
                int end = sentence.offsetByCodePoints(start, fit);
                result.add(sentence.substring(start, end)); start = end;
            }
        }
        return result;
    }
}
