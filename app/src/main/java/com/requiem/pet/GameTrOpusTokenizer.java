package com.requiem.pet;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Pure-Java SentencePiece Unigram tokenizer for Xenova/opus-mt-en-zh tokenizer.json. */
final class GameTrOpusTokenizer {
    static final long EOS_ID = 0L;
    static final long UNK_ID = 1L;
    static final long PAD_ID = 65000L;
    static final long DECODER_START_ID = 65000L;
    private static final char METASPACE = '\u2581';
    private static final int MAX_INPUT_TOKENS = 256;

    private final String[] idToPiece;
    private final Map<String, Integer> pieceToId;
    private final float[] pieceScores;
    private final int maxPieceLen;

    GameTrOpusTokenizer(JSONArray vocab) {
        int n = vocab.length();
        idToPiece = new String[n];
        pieceScores = new float[n];
        pieceToId = new HashMap<>(n * 2);
        int maxLen = 1;
        for (int i = 0; i < n; i++) {
            JSONArray pair = vocab.optJSONArray(i);
            if (pair == null || pair.length() < 2) {
                idToPiece[i] = "";
                pieceScores[i] = -100f;
                continue;
            }
            String piece = pair.optString(0, "");
            float score = (float) pair.optDouble(1, -100.0);
            idToPiece[i] = piece;
            pieceScores[i] = score;
            if (i == EOS_ID || i == UNK_ID || i == PAD_ID || piece.isEmpty()) continue;
            Integer existing = pieceToId.get(piece);
            if (existing == null || score > pieceScores[existing]) {
                pieceToId.put(piece, i);
                if (piece.length() > maxLen) maxLen = piece.length();
            }
        }
        maxPieceLen = maxLen;
    }

    static GameTrOpusTokenizer fromFile(File file) throws Exception {
        byte[] bytes;
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(file.length(), 8 * 1024 * 1024))) {
            byte[] buf = new byte[16384];
            int r;
            while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
            bytes = out.toByteArray();
        }
        return fromJson(new String(bytes, StandardCharsets.UTF_8));
    }

    static GameTrOpusTokenizer fromJson(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        JSONArray vocab = root.getJSONObject("model").getJSONArray("vocab");
        return new GameTrOpusTokenizer(vocab);
    }

    int vocabSize() { return idToPiece.length; }

    long[] encode(String text) {
        if (text == null) return new long[] { EOS_ID };
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return new long[] { EOS_ID };
        String[] words = trimmed.split("\\s+");
        ArrayList<Long> ids = new ArrayList<>(words.length * 2 + 2);
        for (String w : words) {
            if (w.isEmpty()) continue;
            encodeWord(METASPACE + w, ids);
            if (ids.size() >= MAX_INPUT_TOKENS - 1) break;
        }
        if (ids.size() >= MAX_INPUT_TOKENS) {
            ids.subList(MAX_INPUT_TOKENS - 1, ids.size()).clear();
        }
        ids.add(EOS_ID);
        long[] result = new long[ids.size()];
        for (int i = 0; i < ids.size(); i++) result[i] = ids.get(i);
        return result;
    }

    private void encodeWord(String s, List<Long> out) {
        int n = s.length();
        double[] best = new double[n + 1];
        int[] prev = new int[n + 1];
        int[] tokId = new int[n + 1];
        Arrays.fill(best, -1e18);
        Arrays.fill(prev, -1);
        Arrays.fill(tokId, (int) UNK_ID);
        best[0] = 0.0;
        for (int i = 0; i < n; i++) {
            if (best[i] <= -1e17) continue;
            boolean matched = false;
            int limit = Math.min(n, i + maxPieceLen);
            for (int j = i + 1; j <= limit; j++) {
                Integer id = pieceToId.get(s.substring(i, j));
                if (id != null) {
                    matched = true;
                    double sc = best[i] + pieceScores[id];
                    if (sc > best[j]) {
                        best[j] = sc;
                        prev[j] = i;
                        tokId[j] = id;
                    }
                }
            }
            if (!matched) {
                double sc = best[i] - 50.0;
                if (sc > best[i + 1]) {
                    best[i + 1] = sc;
                    prev[i + 1] = i;
                    tokId[i + 1] = (int) UNK_ID;
                }
            }
        }
        ArrayList<Long> wordIds = new ArrayList<>();
        int cur = n;
        while (cur > 0 && prev[cur] >= 0) {
            wordIds.add((long) tokId[cur]);
            cur = prev[cur];
        }
        for (int i = wordIds.size() - 1; i >= 0; i--) out.add(wordIds.get(i));
    }

    String decode(long[] ids) {
        if (ids == null || ids.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (long id : ids) {
            if (id == EOS_ID || id == UNK_ID || id == PAD_ID) continue;
            if (id >= 0 && id < idToPiece.length) sb.append(idToPiece[(int) id]);
        }
        String text = sb.toString().replace(METASPACE, ' ').trim();
        return text.replaceAll("\\s{2,}", " ");
    }
}
