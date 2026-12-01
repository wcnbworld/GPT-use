package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class WallpaperPagePolicyTest {
    @Test public void selectedSideControlsVisibility() {
        assertEquals(1f, WallpaperPagePolicy.alpha("left", 0f), 0f);
        assertEquals(0f, WallpaperPagePolicy.alpha("left", 1f), 0f);
        assertEquals(0f, WallpaperPagePolicy.alpha("right", 0f), 0f);
        assertEquals(1f, WallpaperPagePolicy.alpha("right", 1f), 0f);
    }
    @Test public void middlePageDoesNotShowEitherSide() {
        assertEquals(0f, WallpaperPagePolicy.alpha("left", .5f), 0f);
        assertEquals(0f, WallpaperPagePolicy.alpha("right", .5f), 0f);
    }
    @Test public void unknownPageCannotBeInferredFromBlankness() {
        for (float ratio : new float[]{-1f, 2f, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertEquals(0f, WallpaperPagePolicy.alpha("right", ratio), 0f);
            assertEquals(0f, WallpaperPagePolicy.alpha("left", ratio), 0f);
            assertEquals(1f, WallpaperPagePolicy.alpha("all", ratio), 0f);
        }
    }
    @Test public void sideTransitionsAreMirroredAndMonotonic() {
        float previous = 0f;
        for (int step = 0; step <= 100; step++) {
            float ratio = step / 100f;
            float right = WallpaperPagePolicy.alpha("right", ratio);
            assertTrue(right >= previous);
            assertEquals(right, WallpaperPagePolicy.alpha("left", 1f - ratio), .00001f);
            previous = right;
        }
    }
    @Test public void parsesChinesePageAndScreenLabels() {
        assertEquals(0f, WallpaperPagePolicy.pageRatio("第 1 页，共 5 页"), 0f);
        assertEquals(.5f, WallpaperPagePolicy.pageRatio("第3页，共5页"), 0f);
        assertEquals(1f, WallpaperPagePolicy.pageRatio("第5屏，共5屏"), 0f);
    }
    @Test public void parsesEnglishAndFractionLabels() {
        assertEquals(.5f, WallpaperPagePolicy.pageRatio("Page 2 of 3"), 0f);
        assertEquals(1f, WallpaperPagePolicy.pageRatio("Page 3 / 3"), 0f);
        assertEquals(0f, WallpaperPagePolicy.pageRatio("1 / 3"), 0f);
    }
    @Test public void rejectsMalformedAndOutOfRangeLabels() {
        for (String value : new String[]{"", "空白页", "第0页，共3页", "4/3", "1/0", "999999999999/3", "天气 2/3 更新"})
            assertEquals(value, -1f, WallpaperPagePolicy.pageRatio(value), 0f);
        assertEquals(-1f, WallpaperPagePolicy.pageRatio(null), 0f);
    }
}
