package com.requiem.pet;

import java.text.Normalizer;
import org.json.JSONArray;
import org.json.JSONObject;

/** Suppress repeated proactive lines, without suppressing answers to user questions. */
final class ReplyVariety {
    static boolean shouldSpeak(String reply, JSONArray history, boolean proactive) {
        String trimmed = reply.trim();
        if (trimmed.isEmpty() || "[SILENT]".equals(trimmed)) return false;
        if (!proactive) return true;
        String normalized = normalize(trimmed);
        int checked = 0;
        for (int i = history.length() - 1; i >= 0 && checked < 20; i--) {
            JSONObject item = history.optJSONObject(i);
            if (item == null || !"assistant".equals(item.optString("role"))) continue;
            checked++;
            String previous = normalize(item.optString("content"));
            if (normalized.equals(previous) || similar(normalized, previous)) return false;
        }
        return true;
    }
    private static boolean similar(String current, String previous) {
        if (Math.min(current.length(), previous.length()) < 18) return false;
        if (!current.replaceAll("\\D+", "|").equals(previous.replaceAll("\\D+", "|"))) return false;
        if (Math.min(current.length(), previous.length()) * 4 < Math.max(current.length(), previous.length()) * 3) return false;
        java.util.Set<String> a = pairs(current), b = pairs(previous);
        int intersection = 0;
        for (String pair : a) if (b.contains(pair)) intersection++;
        return intersection * 200 >= (a.size() + b.size()) * 84;
    }
    private static java.util.Set<String> pairs(String text) {
        java.util.Set<String> result = new java.util.HashSet<>();
        for (int i = 1; i < text.length(); i++) result.add(text.substring(i - 1, i + 1));
        return result;
    }
    private static String normalize(String text) {
        String source = Normalizer.normalize(text.trim(), Normalizer.Form.NFKC);
        StringBuilder result = new StringBuilder();
        source.codePoints().filter(Character::isLetterOrDigit).forEach(code -> result.appendCodePoint(Character.toLowerCase(code)));
        // Distinct emoji-only messages must not all become the same empty string.
        return result.length() == 0 ? source : result.toString();
    }
}
