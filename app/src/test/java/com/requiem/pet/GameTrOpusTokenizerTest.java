package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameTrOpusTokenizerTest {
    private static final String SAMPLE_JSON =
        "{\"model\":{\"vocab\":["
        + "[\"</s>\",0.0],"
        + "[\"<unk>\",0.0],"
        + "[\"\\u2581Hello\",-2.0],"
        + "[\"\\u2581world\",-2.5],"
        + "[\"\\u2581\",-4.0],"
        + "[\"He\",-3.5],"
        + "[\"llo\",-3.5],"
        + "[\"!\",-1.5],"
        + "[\"\\u2581你好\",-2.0],"
        + "[\"世界\",-2.0]"
        + "]}}";

    @Test
    public void encodesWithViterbiAndAppendsEos() throws Exception {
        GameTrOpusTokenizer tok = GameTrOpusTokenizer.fromJson(SAMPLE_JSON);
        long[] ids = tok.encode("Hello world!");
        // Prefer full piece "▁Hello" (2) over "▁"+"He"+"llo", then "▁world" (3), "!" (7), EOS (0)
        assertArrayEquals(new long[] { 2L, 3L, 7L, 0L }, ids);
    }

    @Test
    public void fallsBackToUnkForUnknownCharacters() throws Exception {
        GameTrOpusTokenizer tok = GameTrOpusTokenizer.fromJson(SAMPLE_JSON);
        long[] ids = tok.encode("Z");
        assertEquals(GameTrOpusTokenizer.EOS_ID, ids[ids.length - 1]);
        boolean hasUnk = false;
        for (long id : ids) if (id == GameTrOpusTokenizer.UNK_ID) hasUnk = true;
        assertTrue(hasUnk);
    }

    @Test
    public void decodesPiecesAndStripsSpecialTokens() throws Exception {
        GameTrOpusTokenizer tok = GameTrOpusTokenizer.fromJson(SAMPLE_JSON);
        String zh = tok.decode(new long[] { 65000L, 8L, 9L, 7L, 0L });
        assertEquals("你好世界!", zh);
    }
}
